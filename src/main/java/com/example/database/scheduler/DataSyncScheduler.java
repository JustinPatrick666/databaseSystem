package com.example.database.scheduler;

import com.example.database.dto.SyncEvent;
import com.example.database.entity.*;
import com.example.database.repository.mysql.*;
import com.example.database.repository.oracle.*;
import com.example.database.repository.sqlserver.*;
import com.example.database.service.EmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.Instant;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

@Component
@SuppressWarnings({"unused","unchecked","rawtypes"}) // many helper methods are invoked dynamically or kept for future use; suppress analyzer noise
public class DataSyncScheduler {

    private static final Logger logger = LoggerFactory.getLogger(DataSyncScheduler.class);

    @Autowired
    private EmailService emailService;

    @Value("${datasync.conflict.notify:1748486943@qq.com}")
    private String conflictNotifyAddress;

    // Thread pool for non-blocking remote saves with timeout
    private static final ExecutorService executor = Executors.newFixedThreadPool(4);
    private static final long SAVE_TIMEOUT_SECONDS = 15L;

    @Autowired
    private MySqlUserRepository mySqlUserRepository;
    @Autowired
    private OracleUserRepository oracleUserRepository;
    @Autowired
    private SqlServerUserRepository sqlServerUserRepository;

    @Autowired
    private MySqlProductRepository mySqlProductRepository;
    @Autowired
    private OracleProductRepository oracleProductRepository;
    @Autowired
    private SqlServerProductRepository sqlServerProductRepository;

    @Autowired
    private MySqlInventoryRepository mySqlInventoryRepository;
    @Autowired
    private OracleInventoryRepository oracleInventoryRepository;
    @Autowired
    private SqlServerInventoryRepository sqlServerInventoryRepository;

    @Autowired
    private MySqlOrderRepository mySqlOrderRepository;
    @Autowired
    private OracleOrderRepository oracleOrderRepository;
    @Autowired
    private SqlServerOrderRepository sqlServerOrderRepository;

    @Autowired
    private MySqlOrderItemRepository mySqlOrderItemRepository;
    @Autowired
    private OracleOrderItemRepository oracleOrderItemRepository;
    @Autowired
    private SqlServerOrderItemRepository sqlServerOrderItemRepository;

    @Autowired
    private MySqlPaymentRepository mySqlPaymentRepository;
    @Autowired
    private OraclePaymentRepository oraclePaymentRepository;
    @Autowired
    private SqlServerPaymentRepository sqlServerPaymentRepository;

    @Autowired
    private IdSequenceRepository idSequenceRepository; // mysql
    @Autowired
    private OracleIdSequenceRepository oracleIdSequenceRepository;
    @Autowired
    private SqlServerIdSequenceRepository sqlServerIdSequenceRepository;

    // If false, we will skip cleanup (deletions) to avoid removing records created on other sources.
    @Value("${datasync.cleanup.enabled:false}")
    private boolean cleanupEnabled;

    // last run metadata
    private volatile Instant lastRunAt;
    // last completed (successful) run time - used to detect changes since previous successful run
    private volatile Instant lastCompletedAt;
    private volatile String lastRunStatus = "IDLE";

    // in-memory audit buffer (most recent events first)
    private final Deque<SyncEvent> recentEvents = new ArrayDeque<>();
    private final int RECENT_EVENTS_CAP = 1000; // keep last 1000 events
    private final Object eventsLock = new Object();

    private void recordEvent(SyncEvent e) {
        synchronized (eventsLock) {
            recentEvents.addFirst(e);
            while (recentEvents.size() > RECENT_EVENTS_CAP) recentEvents.removeLast();
        }
    }

    public List<SyncEvent> getRecentEvents(int page, int size) {
        synchronized (eventsLock) {
            int from = page * size;
            int to = Math.min(from + size, recentEvents.size());
            if (from >= recentEvents.size()) return Collections.emptyList();
            return new ArrayList<>(recentEvents).subList(from, to);
        }
    }

    /** Acknowledge an event by id in the in-memory buffer. Returns true if found and acknowledged. */
    public boolean acknowledgeEvent(String eventId) {
        synchronized (eventsLock) {
            for (SyncEvent e : recentEvents) {
                if (e.getId() != null && e.getId().equals(eventId)) {
                    e.setAcknowledged(true);
                    return true;
                }
            }
            return false;
        }
    }

    /** Convenience: list recent events without pagination (capped). */
    public List<SyncEvent> listAllRecentEvents() {
        synchronized (eventsLock) {
            return new ArrayList<>(recentEvents);
        }
    }

    // Run a cleanup action only if cleanupEnabled is true
    private void runCleanup(Runnable cleanupTask, String desc) {
        if (!cleanupEnabled) {
            logger.info("Cleanup disabled - skipping {}", desc);
            recordEvent(new SyncEvent(Instant.now(), "SYSTEM", "ALL", desc, "SKIPPED", 0, "cleanup disabled"));
            return;
        }
        try {
            cleanupTask.run();
            recordEvent(new SyncEvent(Instant.now(), "SYSTEM", "ALL", desc, "CLEANED", 0, "cleanup executed"));
        } catch (Exception e) {
            logger.error("Error during cleanup {}", desc, e);
            recordEvent(new SyncEvent(Instant.now(), "SYSTEM", "ALL", desc, "ERROR", 0, e.getMessage()));
        }
    }

    @Scheduled(fixedRate = 60000) // 每60秒执行一次
    public void syncDataFromMySql() {
        // mark run start time and use lastCompletedAt to detect changes since previous successful run
        lastRunAt = Instant.now();
        lastRunStatus = "RUNNING";
        logger.info("Starting data synchronization (timestamp-based merge) among databases...");
        long start = System.currentTimeMillis();
        try {
            // Merge by timestamps: pick latest per-row across sources and upsert to others
            syncUsersByTimestamp();
            syncProductsByTimestamp();
            syncInventoriesByTimestamp();
            syncOrdersByTimestamp();
            syncPaymentsByTimestamp();
            syncIdSequencesByTimestamp();

            lastRunStatus = "SUCCEEDED";
            // on success, update lastCompletedAt so next run can detect changes since now
            lastCompletedAt = lastRunAt;
        } catch (Exception e) {
            logger.error("Unexpected error in syncDataFromMySql", e);
            lastRunStatus = "FAILED: " + e.getMessage();
            recordEvent(new SyncEvent(Instant.now(), "SYSTEM", "ALL", "sync_all", "ERROR", 0, e.getMessage()));
        } finally {
            long elapsed = System.currentTimeMillis() - start;
            logger.info("Data synchronization finished. elapsed={} ms", elapsed);
            recordEvent(new SyncEvent(Instant.now(), "SYSTEM", "ALL", "sync_all", "FINISHED", 0, "elapsed=" + elapsed));
        }
    }

    // helper to run a saveAll with timeout on the executor and record audit
    private void runSaveAllWithTimeout(Runnable saveTask, String targetName, String entityName, int count) {
        Future<?> future = executor.submit(saveTask);
        try {
            logger.info("{}: waiting up to {}s to save {} {}...", targetName, SAVE_TIMEOUT_SECONDS, count, entityName);
            future.get(SAVE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            logger.info("{}: finished saving {} {}", targetName, count, entityName);
            recordEvent(new SyncEvent(Instant.now(), "SYNC", targetName, entityName, "UPSERT", count, "ok"));
        } catch (TimeoutException te) {
            // do not interrupt the running thread; cancel without interrupt to avoid socket interruption
            future.cancel(false);
            logger.error("{}: timeout after {}s when saving {} {}", targetName, SAVE_TIMEOUT_SECONDS, count, entityName);
            recordEvent(new SyncEvent(Instant.now(), "SYNC", targetName, entityName, "TIMEOUT", count, te.getMessage()));
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            logger.error("{}: interrupted when saving {} {}", targetName, count, entityName, ie);
            recordEvent(new SyncEvent(Instant.now(), "SYNC", targetName, entityName, "INTERRUPTED", count, ie.getMessage()));
        } catch (ExecutionException ee) {
            logger.error("{}: execution error when saving {} {}", targetName, count, entityName, ee.getCause());
            recordEvent(new SyncEvent(Instant.now(), "SYNC", targetName, entityName, "ERROR", count, ee.getCause().getMessage()));
        }
    }

    // ---------- Timestamp-based merge implementations ----------

    // USERS
    private void syncUsersByTimestamp() {
        List<User> mysql = mySqlUserRepository.findAll();
        List<User> oracle = oracleUserRepository.findAll();
        List<User> sql = sqlServerUserRepository.findAll();

        Map<String, User> m = mysql.stream().collect(Collectors.toMap(User::getUserId, u -> u));
        Map<String, User> o = oracle.stream().collect(Collectors.toMap(User::getUserId, u -> u));
        Map<String, User> s = sql.stream().collect(Collectors.toMap(User::getUserId, u -> u));

        Set<String> keys = new HashSet<>(); keys.addAll(m.keySet()); keys.addAll(o.keySet()); keys.addAll(s.keySet());

        for (String id : keys) {
            User mu = m.get(id);
            User ou = o.get(id);
            User su = s.get(id);
            // pick newest by updatedAt
            User latest = pickLatestUser(mu, ou, su);
            if (latest == null) continue;
            // upsert to other targets if they are older or missing
            if (latest == mu) {
                // upsert to oracle and sql
                syncToOracle(List.of(mu), "Users");
                syncToSqlServer(List.of(mu), "Users");
            } else if (latest == ou) {
                syncToMySql(List.of(ou), "Users");
                syncToSqlServer(List.of(ou), "Users");
            } else {
                syncToMySql(List.of(su), "Users");
                syncToOracle(List.of(su), "Users");
            }
            // detect conflict: at least two sources were updated since lastCompletedAt and values differ
            int changedCount = 0;
            if (wasUpdatedSince(mu==null?null:mu.getUpdatedAt())) changedCount++;
            if (wasUpdatedSince(ou==null?null:ou.getUpdatedAt())) changedCount++;
            if (wasUpdatedSince(su==null?null:su.getUpdatedAt())) changedCount++;
            boolean valuesDiffer = false;
            if (mu!=null && ou!=null && (valuesDiffer(mu.getUsername(), ou.getUsername()) || valuesDiffer(mu.getEmail(), ou.getEmail()) || valuesDiffer(mu.getPhone(), ou.getPhone()))) valuesDiffer = true;
            if (mu!=null && su!=null && (valuesDiffer(mu.getUsername(), su.getUsername()) || valuesDiffer(mu.getEmail(), su.getEmail()) || valuesDiffer(mu.getPhone(), su.getPhone()))) valuesDiffer = true;
            if (ou!=null && su!=null && (valuesDiffer(ou.getUsername(), su.getUsername()) || valuesDiffer(ou.getEmail(), su.getEmail()) || valuesDiffer(ou.getPhone(), su.getPhone()))) valuesDiffer = true;
            // Send conflict email only when all three sources present and pairwise different
            if (lastCompletedAt != null) {
                Map<String,Object> mm = new HashMap<>();
                mm.put("username", mu==null?null:mu.getUsername()); mm.put("email", mu==null?null:mu.getEmail()); mm.put("phone", mu==null?null:mu.getPhone());
                Map<String,Object> oo = new HashMap<>();
                oo.put("username", ou==null?null:ou.getUsername()); oo.put("email", ou==null?null:ou.getEmail()); oo.put("phone", ou==null?null:ou.getPhone());
                Map<String,Object> ss = new HashMap<>();
                ss.put("username", su==null?null:su.getUsername()); ss.put("email", su==null?null:su.getEmail()); ss.put("phone", su==null?null:su.getPhone());
                if (allThreeDifferent(mm, oo, ss)) {
                    Map<String,Object> chosen = new HashMap<>();
                    chosen.put("username", latest.getUsername()); chosen.put("email", latest.getEmail()); chosen.put("phone", latest.getPhone());
                    String body = buildDiffText("User", id, mm, oo, ss, chosen);
                    emailService.sendConflictAlert("Data conflict detected: User " + id, body, conflictNotifyAddress);
                    recordEvent(new SyncEvent(Instant.now(), "SYNC", "ALL", "User", "CONFLICT_EMAIL_SENT", 1, "email_sent"));
                }
            }
        }
    }

    private User pickLatestUser(User a, User b, User c) {
        User latest = null; LocalDateTime t = null;
        if (a != null && a.getUpdatedAt() != null) { latest = a; t = a.getUpdatedAt(); }
        if (b != null && b.getUpdatedAt() != null && (t == null || b.getUpdatedAt().isAfter(t))) { latest = b; t = b.getUpdatedAt(); }
        if (c != null && c.getUpdatedAt() != null && (t == null || c.getUpdatedAt().isAfter(t))) { latest = c; t = c.getUpdatedAt(); }
        // if timestamps all null, prefer MySQL if present, then Oracle, then SqlServer
        if (latest == null) {
            if (a != null) return a;
            if (b != null) return b;
            return c;
        }
        return latest;
    }

    // PRODUCTS
    private void syncProductsByTimestamp() {
        List<Product> mysql = mySqlProductRepository.findAll();
        List<Product> oracle = oracleProductRepository.findAll();
        List<Product> sql = sqlServerProductRepository.findAll();

        Map<String, Product> m = mysql.stream().collect(Collectors.toMap(Product::getProductId, p -> p));
        Map<String, Product> o = oracle.stream().collect(Collectors.toMap(Product::getProductId, p -> p));
        Map<String, Product> s = sql.stream().collect(Collectors.toMap(Product::getProductId, p -> p));

        Set<String> keys = new HashSet<>(); keys.addAll(m.keySet()); keys.addAll(o.keySet()); keys.addAll(s.keySet());

        for (String id : keys) {
            Product mp = m.get(id);
            Product op = o.get(id);
            Product sp = s.get(id);
            Product latest = pickLatestProduct(mp, op, sp);
            if (latest == null) continue;
            if (latest == mp) {
                syncToOracle(List.of(mp), "Products");
                syncToSqlServer(List.of(mp), "Products");
            } else if (latest == op) {
                syncToMySql(List.of(op), "Products");
                syncToSqlServer(List.of(op), "Products");
            } else {
                syncToMySql(List.of(sp), "Products");
                syncToOracle(List.of(sp), "Products");
            }
            int changedCount = 0;
            if (wasUpdatedSince(mp==null?null:mp.getUpdatedAt())) changedCount++;
            if (wasUpdatedSince(op==null?null:op.getUpdatedAt())) changedCount++;
            if (wasUpdatedSince(sp==null?null:sp.getUpdatedAt())) changedCount++;
            boolean valDiff = (mp!=null && op!=null && (valuesDiffer(mp.getProductName(), op.getProductName()) || valuesDiffer(mp.getPrice(), op.getPrice()) || valuesDiffer(mp.getCategory(), op.getCategory())))
                    || (mp!=null && sp!=null && (valuesDiffer(mp.getProductName(), sp.getProductName()) || valuesDiffer(mp.getPrice(), sp.getPrice()) || valuesDiffer(mp.getCategory(), sp.getCategory())))
                    || (op!=null && sp!=null && (valuesDiffer(op.getProductName(), sp.getProductName()) || valuesDiffer(op.getPrice(), sp.getPrice()) || valuesDiffer(op.getCategory(), sp.getCategory())));
            if (lastCompletedAt != null) {
                Map<String,Object> mm = new HashMap<>(); mm.put("name", mp==null?null:mp.getProductName()); mm.put("price", mp==null?null:mp.getPrice()); mm.put("category", mp==null?null:mp.getCategory());
                Map<String,Object> oo = new HashMap<>(); oo.put("name", op==null?null:op.getProductName()); oo.put("price", op==null?null:op.getPrice()); oo.put("category", op==null?null:op.getCategory());
                Map<String,Object> ss = new HashMap<>(); ss.put("name", sp==null?null:sp.getProductName()); ss.put("price", sp==null?null:sp.getPrice()); ss.put("category", sp==null?null:sp.getCategory());
                if (allThreeDifferent(mm, oo, ss)) {
                    Map<String,Object> chosen = new HashMap<>(); chosen.put("name", latest.getProductName()); chosen.put("price", latest.getPrice()); chosen.put("category", latest.getCategory());
                    String body = buildDiffText("Product", id, mm, oo, ss, chosen);
                    emailService.sendConflictAlert("Data conflict detected: Product " + id, body, conflictNotifyAddress);
                    recordEvent(new SyncEvent(Instant.now(), "SYNC", "ALL", "Product", "CONFLICT_EMAIL_SENT", 1, "email_sent"));
                }
            }
        }
    }

    private Product pickLatestProduct(Product a, Product b, Product c) {
        Product latest = null; LocalDateTime t = null;
        if (a != null && a.getUpdatedAt() != null) { latest = a; t = a.getUpdatedAt(); }
        if (b != null && b.getUpdatedAt() != null && (t == null || b.getUpdatedAt().isAfter(t))) { latest = b; t = b.getUpdatedAt(); }
        if (c != null && c.getUpdatedAt() != null && (t == null || c.getUpdatedAt().isAfter(t))) { latest = c; t = c.getUpdatedAt(); }
        if (latest == null) { if (a != null) return a; if (b != null) return b; return c; }
        return latest;
    }

    // INVENTORY (uses lastUpdated)
    private void syncInventoriesByTimestamp() {
        List<Inventory> mysql = mySqlInventoryRepository.findAll();
        List<Inventory> oracle = oracleInventoryRepository.findAll();
        List<Inventory> sql = sqlServerInventoryRepository.findAll();

        Map<String, Inventory> m = mysql.stream().collect(Collectors.toMap(Inventory::getProductId, i -> i));
        Map<String, Inventory> o = oracle.stream().collect(Collectors.toMap(Inventory::getProductId, i -> i));
        Map<String, Inventory> s = sql.stream().collect(Collectors.toMap(Inventory::getProductId, i -> i));

        Set<String> keys = new HashSet<>(); keys.addAll(m.keySet()); keys.addAll(o.keySet()); keys.addAll(s.keySet());

        for (String id : keys) {
            Inventory mi = m.get(id);
            Inventory oi = o.get(id);
            Inventory si = s.get(id);
            Inventory latest = pickLatestInventory(mi, oi, si);
            if (latest == null) continue;
            if (latest == mi) {
                syncToOracle(List.of(mi), "Inventories");
                syncToSqlServer(List.of(mi), "Inventories");
            } else if (latest == oi) {
                syncToMySql(List.of(oi), "Inventories");
                syncToSqlServer(List.of(oi), "Inventories");
            } else {
                syncToMySql(List.of(si), "Inventories");
                syncToOracle(List.of(si), "Inventories");
            }
            int changedCount = 0;
            if (wasUpdatedSince(mi==null?null:mi.getLastUpdated())) changedCount++;
            if (wasUpdatedSince(oi==null?null:oi.getLastUpdated())) changedCount++;
            if (wasUpdatedSince(si==null?null:si.getLastUpdated())) changedCount++;
            boolean valDiff = (mi!=null && oi!=null && valuesDiffer(mi.getStockQuantity(), oi.getStockQuantity())) || (mi!=null && si!=null && valuesDiffer(mi.getStockQuantity(), si.getStockQuantity())) || (oi!=null && si!=null && valuesDiffer(oi.getStockQuantity(), si.getStockQuantity()));
            if (lastCompletedAt != null) {
                Map<String,Object> mm = new HashMap<>(); mm.put("stockQuantity", mi==null?null:mi.getStockQuantity());
                Map<String,Object> oo = new HashMap<>(); oo.put("stockQuantity", oi==null?null:oi.getStockQuantity());
                Map<String,Object> ss = new HashMap<>(); ss.put("stockQuantity", si==null?null:si.getStockQuantity());
                if (allThreeDifferent(mm, oo, ss)) {
                    Map<String,Object> chosen = new HashMap<>(); chosen.put("stockQuantity", latest.getStockQuantity());
                    String body = buildDiffText("Inventory", id, mm, oo, ss, chosen);
                    emailService.sendConflictAlert("Data conflict detected: Inventory " + id, body, conflictNotifyAddress);
                    recordEvent(new SyncEvent(Instant.now(), "SYNC", "ALL", "Inventory", "CONFLICT_EMAIL_SENT", 1, "email_sent"));
                }
            }
        }
    }

    private Inventory pickLatestInventory(Inventory a, Inventory b, Inventory c) {
        Inventory latest = null; LocalDateTime t = null;
        if (a != null && a.getLastUpdated() != null) { latest = a; t = a.getLastUpdated(); }
        if (b != null && b.getLastUpdated() != null && (t == null || b.getLastUpdated().isAfter(t))) { latest = b; t = b.getLastUpdated(); }
        if (c != null && c.getLastUpdated() != null && (t == null || c.getLastUpdated().isAfter(t))) { latest = c; t = c.getLastUpdated(); }
        if (latest == null) { if (a != null) return a; if (b != null) return b; return c; }
        return latest;
    }

    // ORDERS (use order.updatedAt as authority; also sync associated order items/payments via existing upsert routines)
    private void syncOrdersByTimestamp() {
        List<Order> mysql = mySqlOrderRepository.findAll();
        List<Order> oracle = oracleOrderRepository.findAll();
        List<Order> sql = sqlServerOrderRepository.findAll();

        Map<String, Order> m = mysql.stream().collect(Collectors.toMap(Order::getOrderId, o -> o));
        Map<String, Order> o = oracle.stream().collect(Collectors.toMap(Order::getOrderId, o2 -> o2));
        Map<String, Order> s = sql.stream().collect(Collectors.toMap(Order::getOrderId, o3 -> o3));

        Set<String> keys = new HashSet<>(); keys.addAll(m.keySet()); keys.addAll(o.keySet()); keys.addAll(s.keySet());

        for (String id : keys) {
            Order mo = m.get(id);
            Order oo = o.get(id);
            Order so = s.get(id);
            Order latest = pickLatestOrder(mo, oo, so);
            if (latest == null) continue;
            if (latest == mo) {
                syncToOracle(List.of(mo), "Orders");
                syncToSqlServer(List.of(mo), "Orders");
                // also sync order items and payments by delegating to the existing list-based upsert
                List<OrderItem> items = mySqlOrderItemRepository.findAll().stream().filter(it -> id.equals(it.getOrderId())).collect(Collectors.toList());
                syncToOracle(items, "OrderItems");
                syncToSqlServer(items, "OrderItems");
                List<Payment> pays = mySqlPaymentRepository.findAll().stream().filter(p -> p.getOrder() != null && id.equals(p.getOrder().getOrderId())).collect(Collectors.toList());
                syncToOracle(pays, "Payments");
                syncToSqlServer(pays, "Payments");
            } else if (latest == oo) {
                syncToMySql(List.of(oo), "Orders");
                syncToSqlServer(List.of(oo), "Orders");
                List<OrderItem> items = oracleOrderItemRepository.findAll().stream().filter(it -> id.equals(it.getOrderId())).collect(Collectors.toList());
                syncToMySql(items, "OrderItems");
                syncToSqlServer(items, "OrderItems");
                List<Payment> pays = oraclePaymentRepository.findAll().stream().filter(p -> p.getOrder() != null && id.equals(p.getOrder().getOrderId())).collect(Collectors.toList());
                syncToMySql(pays, "Payments");
                syncToSqlServer(pays, "Payments");
            } else {
                syncToMySql(List.of(so), "Orders");
                syncToOracle(List.of(so), "Orders");
                List<OrderItem> items = sqlServerOrderItemRepository.findAll().stream().filter(it -> id.equals(it.getOrderId())).collect(Collectors.toList());
                syncToMySql(items, "OrderItems");
                syncToOracle(items, "OrderItems");
                List<Payment> pays = sqlServerPaymentRepository.findAll().stream().filter(p -> p.getOrder() != null && id.equals(p.getOrder().getOrderId())).collect(Collectors.toList());
                syncToMySql(pays, "Payments");
                syncToOracle(pays, "Payments");
            }
            int changedCount = 0;
            if (wasUpdatedSince(mo==null?null:mo.getUpdatedAt())) changedCount++;
            if (wasUpdatedSince(oo==null?null:oo.getUpdatedAt())) changedCount++;
            if (wasUpdatedSince(so==null?null:so.getUpdatedAt())) changedCount++;
            boolean valDiff = (mo!=null && oo!=null && (valuesDiffer(mo.getTotalAmount(), oo.getTotalAmount()) || valuesDiffer(mo.getStatus(), oo.getStatus())))
                    || (mo!=null && so!=null && (valuesDiffer(mo.getTotalAmount(), so.getTotalAmount()) || valuesDiffer(mo.getStatus(), so.getStatus())))
                    || (oo!=null && so!=null && (valuesDiffer(oo.getTotalAmount(), so.getTotalAmount()) || valuesDiffer(oo.getStatus(), so.getStatus())));
            if (lastCompletedAt != null) {
                Map<String,Object> mm = new HashMap<>(); mm.put("totalAmount", mo==null?null:mo.getTotalAmount()); mm.put("status", mo==null?null:mo.getStatus());
                Map<String,Object> ooMap = new HashMap<>(); ooMap.put("totalAmount", oo==null?null:oo.getTotalAmount()); ooMap.put("status", oo==null?null:oo.getStatus());
                Map<String,Object> ss = new HashMap<>(); ss.put("totalAmount", so==null?null:so.getTotalAmount()); ss.put("status", so==null?null:so.getStatus());
                if (allThreeDifferent(mm, ooMap, ss)) {
                    Map<String,Object> chosen = new HashMap<>(); chosen.put("totalAmount", latest.getTotalAmount()); chosen.put("status", latest.getStatus());
                    String body = buildDiffText("Order", id, mm, ooMap, ss, chosen);
                    emailService.sendConflictAlert("Data conflict detected: Order " + id, body, conflictNotifyAddress);
                    recordEvent(new SyncEvent(Instant.now(), "SYNC", "ALL", "Order", "CONFLICT_EMAIL_SENT", 1, "email_sent"));
                }
            }
        }
    }

    private Order pickLatestOrder(Order a, Order b, Order c) {
        Order latest = null; LocalDateTime t = null;
        if (a != null && a.getUpdatedAt() != null) { latest = a; t = a.getUpdatedAt(); }
        if (b != null && b.getUpdatedAt() != null && (t == null || b.getUpdatedAt().isAfter(t))) { latest = b; t = b.getUpdatedAt(); }
        if (c != null && c.getUpdatedAt() != null && (t == null || c.getUpdatedAt().isAfter(t))) { latest = c; t = c.getUpdatedAt(); }
        if (latest == null) { if (a != null) return a; if (b != null) return b; return c; }
        return latest;
    }

    // PAYMENTS (use createdAt/payedAt; prefer paidAt if present)
    private void syncPaymentsByTimestamp() {
        List<Payment> mysql = mySqlPaymentRepository.findAll();
        List<Payment> oracle = oraclePaymentRepository.findAll();
        List<Payment> sql = sqlServerPaymentRepository.findAll();

        Map<String, Payment> m = mysql.stream().collect(Collectors.toMap(Payment::getPaymentId, p -> p));
        Map<String, Payment> o = oracle.stream().collect(Collectors.toMap(Payment::getPaymentId, p -> p));
        Map<String, Payment> s = sql.stream().collect(Collectors.toMap(Payment::getPaymentId, p -> p));

        Set<String> keys = new HashSet<>(); keys.addAll(m.keySet()); keys.addAll(o.keySet()); keys.addAll(s.keySet());

        for (String id : keys) {
            Payment mp = m.get(id);
            Payment op = o.get(id);
            Payment sp = s.get(id);
            Payment latest = pickLatestPayment(mp, op, sp);
            if (latest == null) continue;
            if (latest == mp) {
                syncToOracle(List.of(mp), "Payments");
                syncToSqlServer(List.of(mp), "Payments");
            } else if (latest == op) {
                syncToMySql(List.of(op), "Payments");
                syncToSqlServer(List.of(op), "Payments");
            } else {
                syncToMySql(List.of(sp), "Payments");
                syncToOracle(List.of(sp), "Payments");
            }
            int changedCount = 0;
            LocalDateTime mt = (mp==null)?null:(mp.getPaidAt()!=null?mp.getPaidAt():mp.getCreatedAt());
            LocalDateTime ot = (op==null)?null:(op.getPaidAt()!=null?op.getPaidAt():op.getCreatedAt());
            LocalDateTime st = (sp==null)?null:(sp.getPaidAt()!=null?sp.getPaidAt():sp.getCreatedAt());
            if (wasUpdatedSince(mt)) changedCount++;
            if (wasUpdatedSince(ot)) changedCount++;
            if (wasUpdatedSince(st)) changedCount++;
            boolean valDiff = (mp!=null && op!=null && (valuesDiffer(mp.getAmount(), op.getAmount()) || valuesDiffer(mp.getStatus(), op.getStatus())))
                    || (mp!=null && sp!=null && (valuesDiffer(mp.getAmount(), sp.getAmount()) || valuesDiffer(mp.getStatus(), sp.getStatus())))
                    || (op!=null && sp!=null && (valuesDiffer(op.getAmount(), sp.getAmount()) || valuesDiffer(op.getStatus(), sp.getStatus())));
            if (lastCompletedAt != null) {
                Map<String,Object> mm = new HashMap<>(); mm.put("amount", mp==null?null:mp.getAmount()); mm.put("status", mp==null?null:mp.getStatus());
                Map<String,Object> oo = new HashMap<>(); oo.put("amount", op==null?null:op.getAmount()); oo.put("status", op==null?null:op.getStatus());
                Map<String,Object> ss = new HashMap<>(); ss.put("amount", sp==null?null:sp.getAmount()); ss.put("status", sp==null?null:sp.getStatus());
                if (allThreeDifferent(mm, oo, ss)) {
                    Map<String,Object> chosen = new HashMap<>(); chosen.put("amount", latest.getAmount()); chosen.put("status", latest.getStatus());
                    String body = buildDiffText("Payment", id, mm, oo, ss, chosen);
                    emailService.sendConflictAlert("Data conflict detected: Payment " + id, body, conflictNotifyAddress);
                    recordEvent(new SyncEvent(Instant.now(), "SYNC", "ALL", "Payment", "CONFLICT_EMAIL_SENT", 1, "email_sent"));
                }
            }
        }
    }

    private Payment pickLatestPayment(Payment a, Payment b, Payment c) {
        Payment latest = null; LocalDateTime t = null;
        LocalDateTime ta, tb, tc;
        ta = (a == null) ? null : (a.getPaidAt() != null ? a.getPaidAt() : a.getCreatedAt());
        tb = (b == null) ? null : (b.getPaidAt() != null ? b.getPaidAt() : b.getCreatedAt());
        tc = (c == null) ? null : (c.getPaidAt() != null ? c.getPaidAt() : c.getCreatedAt());
        if (ta != null) { latest = a; t = ta; }
        if (tb != null && (t == null || tb.isAfter(t))) { latest = b; t = tb; }
        if (tc != null && (t == null || tc.isAfter(t))) { latest = c; t = tc; }
        if (latest == null) { if (a != null) return a; if (b != null) return b; return c; }
        return latest;
    }

    // IDSEQUENCE: pick highest nextVal
    private void syncIdSequencesByTimestamp() {
        List<IdSequence> mysql = idSequenceRepository.findAll();
        List<IdSequence> oracle = oracleIdSequenceRepository.findAll();
        List<IdSequence> sql = sqlServerIdSequenceRepository.findAll();

        Map<String, IdSequence> m = mysql.stream().collect(Collectors.toMap(IdSequence::getKey, i -> i));
        Map<String, IdSequence> o = oracle.stream().collect(Collectors.toMap(IdSequence::getKey, i -> i));
        Map<String, IdSequence> s = sql.stream().collect(Collectors.toMap(IdSequence::getKey, i -> i));

        Set<String> keys = new HashSet<>(); keys.addAll(m.keySet()); keys.addAll(o.keySet()); keys.addAll(s.keySet());

        for (String key : keys) {
            IdSequence mi = m.get(key);
            IdSequence oi = o.get(key);
            IdSequence si = s.get(key);
            IdSequence latest = pickLatestIdSequence(mi, oi, si);
            if (latest == null) continue;
            if (latest == mi) {
                runSaveAllWithTimeout(() -> idSequenceRepository.saveAll(List.of(mi)), "MySQL", "IdSequence", 1);
                runSaveAllWithTimeout(() -> oracleIdSequenceRepository.saveAll(List.of(mi)), "Oracle", "IdSequence", 1);
                runSaveAllWithTimeout(() -> sqlServerIdSequenceRepository.saveAll(List.of(mi)), "SqlServer", "IdSequence", 1);
            } else if (latest == oi) {
                runSaveAllWithTimeout(() -> idSequenceRepository.saveAll(List.of(oi)), "MySQL", "IdSequence", 1);
                runSaveAllWithTimeout(() -> oracleIdSequenceRepository.saveAll(List.of(oi)), "Oracle", "IdSequence", 1);
                runSaveAllWithTimeout(() -> sqlServerIdSequenceRepository.saveAll(List.of(oi)), "SqlServer", "IdSequence", 1);
            } else {
                runSaveAllWithTimeout(() -> idSequenceRepository.saveAll(List.of(si)), "MySQL", "IdSequence", 1);
                runSaveAllWithTimeout(() -> oracleIdSequenceRepository.saveAll(List.of(si)), "Oracle", "IdSequence", 1);
                runSaveAllWithTimeout(() -> sqlServerIdSequenceRepository.saveAll(List.of(si)), "SqlServer", "IdSequence", 1);
            }
        }
    }

    private IdSequence pickLatestIdSequence(IdSequence a, IdSequence b, IdSequence c) {
        IdSequence latest = null; Long v = null;
        if (a != null) { latest = a; v = a.getNextVal(); }
        if (b != null && (v == null || b.getNextVal() > v)) { latest = b; v = b.getNextVal(); }
        if (c != null && (v == null || c.getNextVal() > v)) { latest = c; v = c.getNextVal(); }
        if (latest == null) { if (a != null) return a; if (b != null) return b; return c; }
        return latest;
    }

    // expose programmatic/manual trigger
    public synchronized void triggerSyncNow() {
        executor.submit(() -> syncDataFromMySql());
    }

    public Instant getLastRunAt() { return lastRunAt; }
    public String getLastRunStatus() { return lastRunStatus; }
    public boolean isCleanupEnabled() { return cleanupEnabled; }
    public void setCleanupEnabled(boolean enabled) { this.cleanupEnabled = enabled; recordEvent(new SyncEvent(Instant.now(), "SYSTEM", "ALL", "cleanup_toggle", enabled ? "ENABLED" : "DISABLED", enabled ? 1 : 0, "set to " + enabled)); }

    // --- New: Sync to MySQL (upsert target using MySQL repositories) ---
    @SuppressWarnings("unchecked")
    public void syncToMySql(List<?> data, String entityName) {
        final List<?> payload = (data == null) ? List.of() : data;
        int count = payload.size();
        switch (entityName) {
            case "Users":
                logger.info("MySQL: scheduling save of {} Users", count);
                List<User> usersToSave = ((List<User>) payload).stream().map(u -> {
                    User nu = new User();
                    nu.setUserId(u.getUserId());
                    nu.setUsername(u.getUsername());
                    nu.setEmail(u.getEmail());
                    nu.setPhone(u.getPhone());
                    nu.setPassword(u.getPassword());
                    nu.setRoles(u.getRoles());
                    nu.setEnabled(u.isEnabled());
                    nu.setLocked(u.isLocked());
                    nu.setCreatedAt(u.getCreatedAt());
                    nu.setUpdatedAt(u.getUpdatedAt());
                    return nu;
                }).collect(Collectors.toList());
                runSaveAllWithTimeout(() -> mySqlUserRepository.saveAll(usersToSave), "MySQL", "Users", count);
                break;
            case "Products":
                logger.info("MySQL: scheduling save of {} Products", count);
                List<Product> productsToSave = ((List<Product>) payload).stream().map(p -> {
                    Product np = new Product();
                    np.setProductId(p.getProductId());
                    np.setProductName(p.getProductName());
                    np.setDescription(p.getDescription());
                    np.setPrice(p.getPrice());
                    np.setCategory(p.getCategory());
                    np.setCreatedAt(p.getCreatedAt());
                    np.setUpdatedAt(p.getUpdatedAt());
                    return np;
                }).collect(Collectors.toList());
                runSaveAllWithTimeout(() -> mySqlProductRepository.saveAll(productsToSave), "MySQL", "Products", count);
                break;
            case "Inventories":
                logger.info("MySQL: scheduling save of {} Inventories", count);
                List<Inventory> invToSave = new ArrayList<>();
                for (Inventory i : (List<Inventory>) payload) {
                    String pid = i.getProductId();
                    if (pid == null) {
                        logger.warn("MySQL: skipping Inventory with null productId");
                        continue;
                    }
                    if (!mySqlProductRepository.existsById(pid)) {
                        logger.warn("MySQL: skipping Inventory for product {} because Product missing in MySQL", pid);
                        continue;
                    }
                    Inventory ni = new Inventory();
                    ni.setProductId(pid);
                    ni.setStockQuantity(i.getStockQuantity());
                    ni.setLastUpdated(i.getLastUpdated());
                    invToSave.add(ni);
                }
                runSaveAllWithTimeout(() -> mySqlInventoryRepository.saveAll(invToSave), "MySQL", "Inventories", count);
                break;
            case "Orders":
                logger.info("MySQL: scheduling save of {} Orders", count);
                List<Order> ordersToSave = ((List<Order>) payload).stream().map(o -> {
                    Order no = new Order();
                    no.setOrderId(o.getOrderId());
                    User u = new User(); u.setUserId(o.getUser().getUserId());
                    no.setUser(u);
                    no.setTotalAmount(o.getTotalAmount());
                    no.setStatus(o.getStatus());
                    no.setCreatedAt(o.getCreatedAt());
                    no.setUpdatedAt(o.getUpdatedAt());
                    return no;
                }).collect(Collectors.toList());
                runSaveAllWithTimeout(() -> mySqlOrderRepository.saveAll(ordersToSave), "MySQL", "Orders", count);
                break;
            case "OrderItems":
                logger.info("MySQL: scheduling save of {} OrderItems", count);
                List<OrderItem> itemsToSave = ((List<OrderItem>) payload).stream().map(it -> {
                    OrderItem ni = new OrderItem();
                    ni.setOrderId(it.getOrderId());
                    ni.setProductId(it.getProductId());
                    if (it.getOrder() != null && it.getOrder().getOrderId() != null) {
                        Order o = new Order();
                        o.setOrderId(it.getOrder().getOrderId());
                        ni.setOrder(o);
                    }
                    if (it.getProduct() != null && it.getProduct().getProductId() != null) {
                        Product p = new Product();
                        p.setProductId(it.getProduct().getProductId());
                        ni.setProduct(p);
                    }
                    ni.setQuantity(it.getQuantity());
                    ni.setUnitPrice(it.getUnitPrice());
                    return ni;
                }).collect(Collectors.toList());
                runSaveAllWithTimeout(() -> mySqlOrderItemRepository.saveAll(itemsToSave), "MySQL", "OrderItems", count);
                break;
            case "Payments":
                logger.info("MySQL: scheduling save of {} Payments", count);
                List<Payment> paysToSave = ((List<Payment>) payload).stream().map(p -> {
                    Payment np = new Payment();
                    np.setPaymentId(p.getPaymentId());
                    Order o = new Order(); o.setOrderId(p.getOrder().getOrderId()); np.setOrder(o);
                    np.setAmount(p.getAmount());
                    np.setPaymentMethod(p.getPaymentMethod());
                    np.setStatus(p.getStatus());
                    np.setPaidAt(p.getPaidAt());
                    np.setCreatedAt(p.getCreatedAt());
                    return np;
                }).collect(Collectors.toList());
                runSaveAllWithTimeout(() -> mySqlPaymentRepository.saveAll(paysToSave), "MySQL", "Payments", count);
                break;
            case "IdSequence":
                logger.info("MySQL: scheduling save of {} IdSequence rows", count);
                List<IdSequence> seqToSave = ((List<IdSequence>) payload).stream().map(s -> {
                    IdSequence ns = new IdSequence();
                    ns.setKey(s.getKey());
                    ns.setNextVal(s.getNextVal());
                    return ns;
                }).collect(Collectors.toList());
                runSaveAllWithTimeout(() -> idSequenceRepository.saveAll(seqToSave), "MySQL", "IdSequence", count);
                break;
            default:
                logger.warn("MySQL: unknown entity {}", entityName);
        }
    }

    // --- New cleanup: remove rows in MySQL that are not present in source ---
    private void cleanupMySqlUsers(Set<String> sourceIds) {
        List<User> targets = mySqlUserRepository.findAll();
        List<String> toDelete = targets.stream().map(User::getUserId).filter(id -> !sourceIds.contains(id)).collect(Collectors.toList());
        if (!toDelete.isEmpty()) {
            logger.info("MySQL: deleting {} Users not present in source", toDelete.size());
            mySqlUserRepository.deleteAllByIdInBatch(toDelete);
        }
    }

    private void cleanupMySqlProducts(Set<String> sourceIds) {
        List<Product> targets = mySqlProductRepository.findAll();
        List<String> toDelete = targets.stream().map(Product::getProductId).filter(id -> !sourceIds.contains(id)).collect(Collectors.toList());
        if (!toDelete.isEmpty()) {
            logger.info("MySQL: deleting {} Products not present in source", toDelete.size());
            mySqlProductRepository.deleteAllByIdInBatch(toDelete);
        }
    }

    private void cleanupMySqlInventories(Set<String> sourceIds) {
        List<Inventory> targets = mySqlInventoryRepository.findAll();
        List<String> toDelete = targets.stream().map(Inventory::getProductId).filter(id -> !sourceIds.contains(id)).collect(Collectors.toList());
        if (!toDelete.isEmpty()) {
            logger.info("MySQL: deleting {} Inventories not present in source", toDelete.size());
            mySqlInventoryRepository.deleteAllByIdInBatch(toDelete);
        }
    }

    private void cleanupMySqlOrders(Set<String> sourceIds) {
        List<Order> targets = mySqlOrderRepository.findAll();
        List<String> toDelete = targets.stream().map(Order::getOrderId).filter(id -> !sourceIds.contains(id)).collect(Collectors.toList());
        if (!toDelete.isEmpty()) {
            logger.info("MySQL: deleting {} Orders not present in source", toDelete.size());
            mySqlOrderRepository.deleteAllByIdInBatch(toDelete);
        }
    }

    private void cleanupMySqlOrderItems(Set<String> sourceKeys) {
        List<OrderItem> targets = mySqlOrderItemRepository.findAll();
        List<OrderItem.OrderItemId> idsToDelete = targets.stream()
                .filter(t -> !sourceKeys.contains(t.getOrderId() + "|" + t.getProductId()))
                .map(t -> {
                    OrderItem.OrderItemId id = new OrderItem.OrderItemId();
                    id.setOrderId(t.getOrderId());
                    id.setProductId(t.getProductId());
                    return id;
                }).collect(Collectors.toList());
        if (!idsToDelete.isEmpty()) {
            logger.info("MySQL: deleting {} OrderItems not present in source", idsToDelete.size());
            mySqlOrderItemRepository.deleteAllByIdInBatch(idsToDelete);
        }
    }

    private void cleanupMySqlPayments(Set<String> sourceIds) {
        List<Payment> targets = mySqlPaymentRepository.findAll();
        List<String> toDelete = targets.stream().map(Payment::getPaymentId).filter(id -> !sourceIds.contains(id)).collect(Collectors.toList());
        if (!toDelete.isEmpty()) {
            logger.info("MySQL: deleting {} Payments not present in source", toDelete.size());
            mySqlPaymentRepository.deleteAllByIdInBatch(toDelete);
        }
    }

    private void cleanupMySqlIdSequences(Set<String> sourceKeys) {
        List<IdSequence> targets = idSequenceRepository.findAll();
        List<String> toDelete = targets.stream().map(IdSequence::getKey).filter(k -> !sourceKeys.contains(k)).collect(Collectors.toList());
        if (!toDelete.isEmpty()) {
            logger.info("MySQL: deleting {} IdSequence rows not present in source", toDelete.size());
            idSequenceRepository.deleteAllByIdInBatch(toDelete);
        }
    }

    // --- Sync as target: Oracle -> MySQL (existing behavior preserved) ---
    @SuppressWarnings("unchecked")
    public void syncToOracle(List<?> data, String entityName) {
        final List<?> payload = (data == null) ? List.of() : data;
        int count = payload.size();
        switch (entityName) {
            case "Users":
                logger.info("Oracle: scheduling save of {} Users", count);
                List<User> usersToSave = ((List<User>) payload).stream().map(u -> {
                    User nu = new User();
                    nu.setUserId(u.getUserId());
                    nu.setUsername(u.getUsername());
                    nu.setEmail(u.getEmail());
                    nu.setPhone(u.getPhone());
                    nu.setPassword(u.getPassword());
                    nu.setRoles(u.getRoles());
                    nu.setEnabled(u.isEnabled());
                    nu.setLocked(u.isLocked());
                    nu.setCreatedAt(u.getCreatedAt());
                    nu.setUpdatedAt(u.getUpdatedAt());
                    return nu;
                }).collect(Collectors.toList());
                runSaveAllWithTimeout(() -> oracleUserRepository.saveAll(usersToSave), "Oracle", "Users", count);
                break;
            case "Products":
                logger.info("Oracle: scheduling save of {} Products", count);
                List<Product> productsToSave = ((List<Product>) payload).stream().map(p -> {
                    Product np = new Product();
                    np.setProductId(p.getProductId());
                    np.setProductName(p.getProductName());
                    np.setDescription(p.getDescription());
                    np.setPrice(p.getPrice());
                    np.setCategory(p.getCategory());
                    np.setCreatedAt(p.getCreatedAt());
                    np.setUpdatedAt(p.getUpdatedAt());
                    return np;
                }).collect(Collectors.toList());
                runSaveAllWithTimeout(() -> oracleProductRepository.saveAll(productsToSave), "Oracle", "Products", count);
                break;
            case "Inventories":
                logger.info("Oracle: scheduling save of {} Inventories", count);
                List<Inventory> invToSave = new ArrayList<>();
                for (Inventory i : (List<Inventory>) payload) {
                    String pid = i.getProductId();
                    if (pid == null) {
                        logger.warn("Oracle: skipping Inventory with null productId");
                        continue;
                    }
                    // ensure the referenced product already exists in Oracle; if not, skip and log
                    if (!oracleProductRepository.existsById(pid)) {
                        logger.warn("Oracle: skipping Inventory for product {} because Product missing in Oracle", pid);
                        continue;
                    }
                    Inventory ni = new Inventory();
                    ni.setProductId(pid);
                    ni.setStockQuantity(i.getStockQuantity());
                    ni.setLastUpdated(i.getLastUpdated());
                    invToSave.add(ni);
                }
                runSaveAllWithTimeout(() -> oracleInventoryRepository.saveAll(invToSave), "Oracle", "Inventories", count);
                break;
            case "Orders":
                logger.info("Oracle: scheduling save of {} Orders", count);
                List<Order> ordersToSave = ((List<Order>) payload).stream().map(o -> {
                    Order no = new Order();
                    no.setOrderId(o.getOrderId());
                    User u = new User(); u.setUserId(o.getUser().getUserId());
                    no.setUser(u);
                    no.setTotalAmount(o.getTotalAmount());
                    no.setStatus(o.getStatus());
                    no.setCreatedAt(o.getCreatedAt());
                    no.setUpdatedAt(o.getUpdatedAt());
                    return no;
                }).collect(Collectors.toList());
                runSaveAllWithTimeout(() -> oracleOrderRepository.saveAll(ordersToSave), "Oracle", "Orders", count);
                break;
            case "OrderItems":
                logger.info("Oracle: scheduling save of {} OrderItems", count);
                List<OrderItem> itemsToSave = ((List<OrderItem>) payload).stream().map(it -> {
                    OrderItem ni = new OrderItem();
                    // set composite key fields directly
                    ni.setOrderId(it.getOrderId());
                    ni.setProductId(it.getProductId());

                    // set lightweight relations (only ids) to avoid attaching original entities
                    if (it.getOrder() != null && it.getOrder().getOrderId() != null) {
                        Order o = new Order();
                        o.setOrderId(it.getOrder().getOrderId());
                        ni.setOrder(o);
                    }
                    if (it.getProduct() != null && it.getProduct().getProductId() != null) {
                        Product p = new Product();
                        p.setProductId(it.getProduct().getProductId());
                        ni.setProduct(p);
                    }

                    ni.setQuantity(it.getQuantity());
                    ni.setUnitPrice(it.getUnitPrice());
                    return ni;
                }).collect(Collectors.toList());
                runSaveAllWithTimeout(() -> oracleOrderItemRepository.saveAll(itemsToSave), "Oracle", "OrderItems", count);
                break;
            case "Payments":
                logger.info("Oracle: scheduling save of {} Payments", count);
                List<Payment> paysToSave = ((List<Payment>) payload).stream().map(p -> {
                    Payment np = new Payment();
                    np.setPaymentId(p.getPaymentId());
                    Order o = new Order(); o.setOrderId(p.getOrder().getOrderId()); np.setOrder(o);
                    np.setAmount(p.getAmount());
                    np.setPaymentMethod(p.getPaymentMethod());
                    np.setStatus(p.getStatus());
                    np.setPaidAt(p.getPaidAt());
                    np.setCreatedAt(p.getCreatedAt());
                    return np;
                }).collect(Collectors.toList());
                runSaveAllWithTimeout(() -> oraclePaymentRepository.saveAll(paysToSave), "Oracle", "Payments", count);
                break;
            case "IdSequence":
                logger.info("Oracle: scheduling save of {} IdSequence rows", count);
                List<IdSequence> seqToSave = ((List<IdSequence>) payload).stream().map(s -> {
                    IdSequence ns = new IdSequence();
                    ns.setKey(s.getKey());
                    ns.setNextVal(s.getNextVal());
                    return ns;
                }).collect(Collectors.toList());
                runSaveAllWithTimeout(() -> oracleIdSequenceRepository.saveAll(seqToSave), "Oracle", "IdSequence", count);
                break;
            default:
                logger.warn("Oracle: unknown entity {}", entityName);
        }
    }

    // --- Sync as source: Oracle -> MySQL & SqlServer (existing behavior preserved) ---
    private void syncUsers() {
        List<User> users = mySqlUserRepository.findAll();
        logger.info("MySQL: found {} Users to sync", users.size());
        syncToOracle(users, "Users");
        syncToSqlServer(users, "Users");

        // cleanup deletes on targets
        Set<String> mysqlIds = users.stream().map(User::getUserId).collect(Collectors.toSet());
        cleanupOracleUsers(mysqlIds);
        cleanupSqlServerUsers(mysqlIds);
    }

    private void cleanupOracleUsers(Set<String> mysqlIds) {
        List<User> targets = oracleUserRepository.findAll();
        List<String> toDelete = targets.stream().map(User::getUserId).filter(id -> !mysqlIds.contains(id)).collect(Collectors.toList());
        if (!toDelete.isEmpty()) {
            logger.info("Oracle: deleting {} Users not present in MySQL", toDelete.size());
            oracleUserRepository.deleteAllByIdInBatch(toDelete);
        }
    }

    private void cleanupSqlServerUsers(Set<String> mysqlIds) {
        List<User> targets = sqlServerUserRepository.findAll();
        List<String> toDelete = targets.stream().map(User::getUserId).filter(id -> !mysqlIds.contains(id)).collect(Collectors.toList());
        if (!toDelete.isEmpty()) {
            logger.info("SqlServer: deleting {} Users not present in MySQL", toDelete.size());
            sqlServerUserRepository.deleteAllByIdInBatch(toDelete);
        }
    }

    private void syncProducts() {
        List<Product> products = mySqlProductRepository.findAll();
        logger.info("MySQL: found {} Products to sync", products.size());
        syncToOracle(products, "Products");
        syncToSqlServer(products, "Products");

        Set<String> mysqlIds = products.stream().map(Product::getProductId).collect(Collectors.toSet());
        cleanupOracleProducts(mysqlIds);
        cleanupSqlServerProducts(mysqlIds);
    }

    private void cleanupOracleProducts(Set<String> mysqlIds) {
        List<Product> targets = oracleProductRepository.findAll();
        List<String> toDelete = targets.stream().map(Product::getProductId).filter(id -> !mysqlIds.contains(id)).collect(Collectors.toList());
        if (!toDelete.isEmpty()) {
            logger.info("Oracle: deleting {} Products not present in MySQL", toDelete.size());
            oracleProductRepository.deleteAllByIdInBatch(toDelete);
        }
    }

    private void cleanupSqlServerProducts(Set<String> mysqlIds) {
        List<Product> targets = sqlServerProductRepository.findAll();
        List<String> toDelete = targets.stream().map(Product::getProductId).filter(id -> !mysqlIds.contains(id)).collect(Collectors.toList());
        if (!toDelete.isEmpty()) {
            logger.info("SqlServer: deleting {} Products not present in MySQL", toDelete.size());
            sqlServerProductRepository.deleteAllByIdInBatch(toDelete);
        }
    }

    private void syncInventories() {
        List<Inventory> inventories = mySqlInventoryRepository.findAll();
        logger.info("MySQL: found {} Inventories to sync", inventories.size());
        syncToOracle(inventories, "Inventories");
        syncToSqlServer(inventories, "Inventories");

        Set<String> mysqlIds = inventories.stream().map(Inventory::getProductId).collect(Collectors.toSet());
        cleanupOracleInventories(mysqlIds);
        cleanupSqlServerInventories(mysqlIds);
    }

    private void cleanupOracleInventories(Set<String> mysqlIds) {
        List<Inventory> targets = oracleInventoryRepository.findAll();
        List<String> toDelete = targets.stream().map(Inventory::getProductId).filter(id -> !mysqlIds.contains(id)).collect(Collectors.toList());
        if (!toDelete.isEmpty()) {
            logger.info("Oracle: deleting {} Inventories not present in MySQL", toDelete.size());
            oracleInventoryRepository.deleteAllByIdInBatch(toDelete);
        }
    }

    private void cleanupSqlServerInventories(Set<String> mysqlIds) {
        List<Inventory> targets = sqlServerInventoryRepository.findAll();
        List<String> toDelete = targets.stream().map(Inventory::getProductId).filter(id -> !mysqlIds.contains(id)).collect(Collectors.toList());
        if (!toDelete.isEmpty()) {
            logger.info("SqlServer: deleting {} Inventories not present in MySQL", toDelete.size());
            sqlServerInventoryRepository.deleteAllByIdInBatch(toDelete);
        }
    }

    private void syncOrders() {
        List<Order> orders = mySqlOrderRepository.findAll();
        logger.info("MySQL: found {} Orders to sync", orders.size());
        syncToOracle(orders, "Orders");
        syncToSqlServer(orders, "Orders");

        Set<String> mysqlIds = orders.stream().map(Order::getOrderId).collect(Collectors.toSet());
        cleanupOracleOrders(mysqlIds);
        cleanupSqlServerOrders(mysqlIds);
    }

    private void cleanupOracleOrders(Set<String> mysqlIds) {
        List<Order> targets = oracleOrderRepository.findAll();
        List<String> toDelete = targets.stream().map(Order::getOrderId).filter(id -> !mysqlIds.contains(id)).collect(Collectors.toList());
        if (!toDelete.isEmpty()) {
            logger.info("Oracle: deleting {} Orders not present in MySQL", toDelete.size());
            oracleOrderRepository.deleteAllByIdInBatch(toDelete);
        }
    }

    private void cleanupSqlServerOrders(Set<String> mysqlIds) {
        List<Order> targets = sqlServerOrderRepository.findAll();
        List<String> toDelete = targets.stream().map(Order::getOrderId).filter(id -> !mysqlIds.contains(id)).collect(Collectors.toList());
        if (!toDelete.isEmpty()) {
            logger.info("SqlServer: deleting {} Orders not present in MySQL", toDelete.size());
            sqlServerOrderRepository.deleteAllByIdInBatch(toDelete);
        }
    }

    private void syncOrderItems() {
        List<OrderItem> orderItems = mySqlOrderItemRepository.findAll();
        logger.info("MySQL: found {} OrderItems to sync", orderItems.size());
        syncToOracle(orderItems, "OrderItems");
        syncToSqlServer(orderItems, "OrderItems");

        Set<String> mysqlKeys = orderItems.stream().map(oi -> oi.getOrderId() + "|" + oi.getProductId()).collect(Collectors.toSet());
        cleanupOracleOrderItems(mysqlKeys);
        cleanupSqlServerOrderItems(mysqlKeys);
    }

    private void cleanupOracleOrderItems(Set<String> mysqlKeys) {
        List<OrderItem> targets = oracleOrderItemRepository.findAll();
        List<OrderItem.OrderItemId> idsToDelete = targets.stream()
                .filter(t -> !mysqlKeys.contains(t.getOrderId() + "|" + t.getProductId()))
                .map(t -> {
                    OrderItem.OrderItemId id = new OrderItem.OrderItemId();
                    id.setOrderId(t.getOrderId());
                    id.setProductId(t.getProductId());
                    return id;
                }).collect(Collectors.toList());
        if (!idsToDelete.isEmpty()) {
            logger.info("Oracle: deleting {} OrderItems not present in MySQL", idsToDelete.size());
            oracleOrderItemRepository.deleteAllByIdInBatch(idsToDelete);
        }
    }

    private void cleanupSqlServerOrderItems(Set<String> mysqlKeys) {
        List<OrderItem> targets = sqlServerOrderItemRepository.findAll();
        List<OrderItem.OrderItemId> idsToDelete = targets.stream()
                .filter(t -> !mysqlKeys.contains(t.getOrderId() + "|" + t.getProductId()))
                .map(t -> {
                    OrderItem.OrderItemId id = new OrderItem.OrderItemId();
                    id.setOrderId(t.getOrderId());
                    id.setProductId(t.getProductId());
                    return id;
                }).collect(Collectors.toList());
        if (!idsToDelete.isEmpty()) {
            logger.info("SqlServer: deleting {} OrderItems not present in MySQL", idsToDelete.size());
            sqlServerOrderItemRepository.deleteAllByIdInBatch(idsToDelete);
        }
    }

    private void syncPayments() {
        List<Payment> payments = mySqlPaymentRepository.findAll();
        logger.info("MySQL: found {} Payments to sync", payments.size());
        syncToOracle(payments, "Payments");
        syncToSqlServer(payments, "Payments");

        Set<String> mysqlIds = payments.stream().map(Payment::getPaymentId).collect(Collectors.toSet());
        cleanupOraclePayments(mysqlIds);
        cleanupSqlServerPayments(mysqlIds);
    }

    private void cleanupOraclePayments(Set<String> mysqlIds) {
        List<Payment> targets = oraclePaymentRepository.findAll();
        List<String> toDelete = targets.stream().map(Payment::getPaymentId).filter(id -> !mysqlIds.contains(id)).collect(Collectors.toList());
        if (!toDelete.isEmpty()) {
            logger.info("Oracle: deleting {} Payments not present in MySQL", toDelete.size());
            oraclePaymentRepository.deleteAllByIdInBatch(toDelete);
        }
    }

    private void cleanupSqlServerPayments(Set<String> mysqlIds) {
        List<Payment> targets = sqlServerPaymentRepository.findAll();
        List<String> toDelete = targets.stream().map(Payment::getPaymentId).filter(id -> !mysqlIds.contains(id)).collect(Collectors.toList());
        if (!toDelete.isEmpty()) {
            logger.info("SqlServer: deleting {} Payments not present in MySQL", toDelete.size());
            sqlServerPaymentRepository.deleteAllByIdInBatch(toDelete);
        }
    }

    private void syncIdSequences() {
        List<IdSequence> seqs = idSequenceRepository.findAll();
        logger.info("MySQL: found {} IdSequence rows to sync", seqs.size());
        if (!seqs.isEmpty()) {
            String keys = seqs.stream().map(IdSequence::getKey).collect(Collectors.joining(","));
            logger.info("MySQL IdSequence keys: {}", keys);
        }
        // upsert to targets with error handling
        try {
            syncToOracle(seqs, "IdSequence");
        } catch (Exception e) {
            logger.error("Error syncing IdSequence to Oracle", e);
        }
        try {
            syncToSqlServer(seqs, "IdSequence");
        } catch (Exception e) {
            logger.error("Error syncing IdSequence to SqlServer", e);
        }

        // cleanup: remove rows in targets that are not in MySQL
        Set<String> mysqlKeys = seqs.stream().map(IdSequence::getKey).collect(Collectors.toSet());
        cleanupOracleIdSequences(mysqlKeys);
        cleanupSqlServerIdSequences(mysqlKeys);
    }

    private void cleanupOracleIdSequences(Set<String> mysqlKeys) {
        List<IdSequence> targets = oracleIdSequenceRepository.findAll();
        List<String> toDelete = targets.stream().map(IdSequence::getKey).filter(k -> !mysqlKeys.contains(k)).collect(Collectors.toList());
        if (!toDelete.isEmpty()) {
            logger.info("Oracle: deleting {} IdSequence rows not present in MySQL", toDelete.size());
            oracleIdSequenceRepository.deleteAllByIdInBatch(toDelete);
        }
    }

    private void cleanupSqlServerIdSequences(Set<String> mysqlKeys) {
        List<IdSequence> targets = sqlServerIdSequenceRepository.findAll();
        List<String> toDelete = targets.stream().map(IdSequence::getKey).filter(k -> !mysqlKeys.contains(k)).collect(Collectors.toList());
        if (!toDelete.isEmpty()) {
            logger.info("SqlServer: deleting {} IdSequence rows not present in MySQL", toDelete.size());
            sqlServerIdSequenceRepository.deleteAllByIdInBatch(toDelete);
        }
    }

    private String buildDiffText(String entityName, String id, Map<String,Object> mysqlMap, Map<String,Object> oracleMap, Map<String,Object> sqlMap, Map<String,Object> chosen) {
        StringBuilder sb = new StringBuilder();
        sb.append("为 ").append(entityName).append(" id=").append(id).append("检测到冲突\n\n");
        sb.append("MySQL:\n"); if (mysqlMap!=null) mysqlMap.forEach((k,v)-> sb.append("  ").append(k).append(": ").append(v).append("\n"));
        sb.append("\nOracle:\n"); if (oracleMap!=null) oracleMap.forEach((k,v)-> sb.append("  ").append(k).append(": ").append(v).append("\n"));
        sb.append("\nSqlServer:\n"); if (sqlMap!=null) sqlMap.forEach((k,v)-> sb.append("  ").append(k).append(": ").append(v).append("\n"));
        sb.append("\n已自动为您选择最新修改:\n"); if (chosen!=null) chosen.forEach((k,v)-> sb.append("  ").append(k).append(": ").append(v).append("\n"));
        sb.append("\n请及时检查并解决数据库中的冲突.");
        return sb.toString();
    }

    private boolean wasUpdatedSince(LocalDateTime ts) {
        if (ts == null || lastCompletedAt == null) return false;
        LocalDateTime last = LocalDateTime.ofInstant(lastCompletedAt, ZoneId.systemDefault());
        return ts.isAfter(last);
    }

    private boolean valuesDiffer(Object a, Object b) {
        // treat null vs non-null as different; otherwise use equals
        if (a == b) return false;
        if (a == null || b == null) return true;
        // Special-case BigDecimal (scale may differ) if needed
        try {
            if (a instanceof java.math.BigDecimal && b instanceof java.math.BigDecimal) {
                return ((java.math.BigDecimal) a).compareTo((java.math.BigDecimal) b) != 0;
            }
        } catch (Throwable ignore) {}
        return !a.equals(b);
    }

    /**
     * Return true if all three provided maps are non-null and pairwise different (no two are equal).
     * Used for stricter conflict detection: only treat as conflict when all three DB values disagree.
     */
    private boolean allThreeDifferent(Map<String, Object> a, Map<String, Object> b, Map<String, Object> c) {
        if (a == null || b == null || c == null) return false;
        return !a.equals(b) && !a.equals(c) && !b.equals(c);
    }

    // --- New: Sync to SqlServer ---
    @SuppressWarnings("unchecked")
    public void syncToSqlServer(List<?> data, String entityName) {
        final List<?> payload = (data == null) ? List.of() : data;
        int count = payload.size();
        switch (entityName) {
            case "Users":
                logger.info("SqlServer: scheduling save of {} Users", count);
                List<User> usersToSave = ((List<User>) payload).stream().map(u -> {
                    User nu = new User();
                    nu.setUserId(u.getUserId());
                    nu.setUsername(u.getUsername());
                    nu.setEmail(u.getEmail());
                    nu.setPhone(u.getPhone());
                    nu.setPassword(u.getPassword());
                    nu.setRoles(u.getRoles());
                    nu.setEnabled(u.isEnabled());
                    nu.setLocked(u.isLocked());
                    nu.setCreatedAt(u.getCreatedAt());
                    nu.setUpdatedAt(u.getUpdatedAt());
                    return nu;
                }).collect(Collectors.toList());
                runSaveAllWithTimeout(() -> sqlServerUserRepository.saveAll(usersToSave), "SqlServer", "Users", count);
                break;
            case "Products":
                logger.info("SqlServer: scheduling save of {} Products", count);
                List<Product> productsToSave = ((List<Product>) payload).stream().map(p -> {
                    Product np = new Product();
                    np.setProductId(p.getProductId());
                    np.setProductName(p.getProductName());
                    np.setDescription(p.getDescription());
                    np.setPrice(p.getPrice());
                    np.setCategory(p.getCategory());
                    np.setCreatedAt(p.getCreatedAt());
                    np.setUpdatedAt(p.getUpdatedAt());
                    return np;
                }).collect(Collectors.toList());
                runSaveAllWithTimeout(() -> sqlServerProductRepository.saveAll(productsToSave), "SqlServer", "Products", count);
                break;
            case "Inventories":
                logger.info("SqlServer: scheduling save of {} Inventories", count);
                List<Inventory> invToSave = new ArrayList<>();
                for (Inventory i : (List<Inventory>) payload) {
                    String pid = i.getProductId();
                    if (pid == null) {
                        logger.warn("SqlServer: skipping Inventory with null productId");
                        continue;
                    }
                    if (!sqlServerProductRepository.existsById(pid)) {
                        logger.warn("SqlServer: skipping Inventory for product {} because Product missing in SqlServer", pid);
                        continue;
                    }
                    Inventory ni = new Inventory();
                    ni.setProductId(pid);
                    ni.setStockQuantity(i.getStockQuantity());
                    ni.setLastUpdated(i.getLastUpdated());
                    invToSave.add(ni);
                }
                runSaveAllWithTimeout(() -> sqlServerInventoryRepository.saveAll(invToSave), "SqlServer", "Inventories", count);
                break;
            case "Orders":
                logger.info("SqlServer: scheduling save of {} Orders", count);
                List<Order> ordersToSave = ((List<Order>) payload).stream().map(o -> {
                    Order no = new Order();
                    no.setOrderId(o.getOrderId());
                    User u = new User(); u.setUserId(o.getUser().getUserId());
                    no.setUser(u);
                    no.setTotalAmount(o.getTotalAmount());
                    no.setStatus(o.getStatus());
                    no.setCreatedAt(o.getCreatedAt());
                    no.setUpdatedAt(o.getUpdatedAt());
                    return no;
                }).collect(Collectors.toList());
                runSaveAllWithTimeout(() -> sqlServerOrderRepository.saveAll(ordersToSave), "SqlServer", "Orders", count);
                break;
            case "OrderItems":
                logger.info("SqlServer: scheduling save of {} OrderItems", count);
                List<OrderItem> itemsToSave = ((List<OrderItem>) payload).stream().map(it -> {
                    OrderItem ni = new OrderItem();
                    ni.setOrderId(it.getOrderId());
                    ni.setProductId(it.getProductId());
                    if (it.getOrder() != null && it.getOrder().getOrderId() != null) { Order o = new Order(); o.setOrderId(it.getOrder().getOrderId()); ni.setOrder(o); }
                    if (it.getProduct() != null && it.getProduct().getProductId() != null) { Product p = new Product(); p.setProductId(it.getProduct().getProductId()); ni.setProduct(p); }
                    ni.setQuantity(it.getQuantity()); ni.setUnitPrice(it.getUnitPrice());
                    return ni;
                }).collect(Collectors.toList());
                runSaveAllWithTimeout(() -> sqlServerOrderItemRepository.saveAll(itemsToSave), "SqlServer", "OrderItems", count);
                break;
            case "Payments":
                logger.info("SqlServer: scheduling save of {} Payments", count);
                List<Payment> paysToSave = ((List<Payment>) payload).stream().map(p -> {
                    Payment np = new Payment();
                    np.setPaymentId(p.getPaymentId());
                    Order o = new Order(); o.setOrderId(p.getOrder().getOrderId()); np.setOrder(o);
                    np.setAmount(p.getAmount()); np.setPaymentMethod(p.getPaymentMethod()); np.setStatus(p.getStatus()); np.setPaidAt(p.getPaidAt()); np.setCreatedAt(p.getCreatedAt());
                    return np;
                }).collect(Collectors.toList());
                runSaveAllWithTimeout(() -> sqlServerPaymentRepository.saveAll(paysToSave), "SqlServer", "Payments", count);
                break;
            case "IdSequence":
                logger.info("SqlServer: scheduling save of {} IdSequence rows", count);
                List<IdSequence> seqToSave = ((List<IdSequence>) payload).stream().map(s -> { IdSequence ns = new IdSequence(); ns.setKey(s.getKey()); ns.setNextVal(s.getNextVal()); return ns; }).collect(Collectors.toList());
                runSaveAllWithTimeout(() -> sqlServerIdSequenceRepository.saveAll(seqToSave), "SqlServer", "IdSequence", count);
                break;
            default:
                logger.warn("SqlServer: unknown entity {}", entityName);
        }
    }
}
