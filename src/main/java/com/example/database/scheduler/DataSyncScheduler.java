package com.example.database.scheduler;

import com.example.database.entity.*;
import com.example.database.repository.mysql.*;
import com.example.database.repository.oracle.*;
import com.example.database.repository.sqlserver.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

@Component
public class DataSyncScheduler {

    private static final Logger logger = LoggerFactory.getLogger(DataSyncScheduler.class);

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

    // Run a cleanup action only if cleanupEnabled is true
    private void runCleanup(Runnable cleanupTask, String desc) {
        if (!cleanupEnabled) {
            logger.info("Cleanup disabled - skipping {}", desc);
            return;
        }
        try {
            cleanupTask.run();
        } catch (Exception e) {
            logger.error("Error during cleanup {}", desc, e);
        }
    }

    @Scheduled(fixedRate = 60000) // 每60秒执行一次
    public void syncDataFromMySql() {
        logger.info("Starting data synchronization from MySQL to other databases...");
        long start = System.currentTimeMillis();
        try {
            // new behavior: allow any DB to be a source. We will sync in order Oracle -> others, SqlServer -> others, MySQL -> others
            // this keeps MySQL as authoritative (last applied), but ensures changes in any DB propagate.
            syncFromOracle();
            syncFromSqlServer();
            syncFromMySql();
        } catch (Exception e) {
            logger.error("Unexpected error in syncDataFromMySql", e);
        } finally {
            long elapsed = System.currentTimeMillis() - start;
            logger.info("Data synchronization finished. elapsed={} ms", elapsed);
        }
    }

    // helper to run a saveAll with timeout on the executor
    private void runSaveAllWithTimeout(Runnable saveTask, String targetName, String entityName, int count) {
        Future<?> future = executor.submit(saveTask);
        try {
            logger.info("{}: waiting up to {}s to save {} {}...", targetName, SAVE_TIMEOUT_SECONDS, count, entityName);
            future.get(SAVE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            logger.info("{}: finished saving {} {}", targetName, count, entityName);
        } catch (TimeoutException te) {
            // do not interrupt the running thread; cancel without interrupt to avoid socket interruption
            future.cancel(false);
            logger.error("{}: timeout after {}s when saving {} {}", targetName, SAVE_TIMEOUT_SECONDS, count, entityName);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            logger.error("{}: interrupted when saving {} {}", targetName, count, entityName, ie);
        } catch (ExecutionException ee) {
            logger.error("{}: execution error when saving {} {}", targetName, count, entityName, ee.getCause());
        }
    }

    // --- Sync as source: Oracle -> MySQL & SqlServer ---
    private void syncFromOracle() {
        // Users
        List<User> users = oracleUserRepository.findAll();
        logger.info("Oracle(source): found {} Users to sync", users.size());
        syncToMySql(users, "Users");
        syncToSqlServer(users, "Users");
        // cleanup targets based on Oracle source
        Set<String> ids = users.stream().map(User::getUserId).collect(Collectors.toSet());
        runCleanup(() -> cleanupMySqlUsers(ids), "cleanupMySqlUsers");
        runCleanup(() -> cleanupSqlServerUsers(ids), "cleanupSqlServerUsers");

        // Products
        List<Product> products = oracleProductRepository.findAll();
        logger.info("Oracle(source): found {} Products to sync", products.size());
        syncToMySql(products, "Products");
        syncToSqlServer(products, "Products");
        Set<String> pids = products.stream().map(Product::getProductId).collect(Collectors.toSet());
        runCleanup(() -> cleanupMySqlProducts(pids), "cleanupMySqlProducts");
        runCleanup(() -> cleanupSqlServerProducts(pids), "cleanupSqlServerProducts");

        // Inventories
        List<Inventory> invs = oracleInventoryRepository.findAll();
        logger.info("Oracle(source): found {} Inventories to sync", invs.size());
        syncToMySql(invs, "Inventories");
        syncToSqlServer(invs, "Inventories");
        Set<String> invIds = invs.stream().map(Inventory::getProductId).collect(Collectors.toSet());
        runCleanup(() -> cleanupMySqlInventories(invIds), "cleanupMySqlInventories");
        runCleanup(() -> cleanupSqlServerInventories(invIds), "cleanupSqlServerInventories");

        // Orders
        List<Order> orders = oracleOrderRepository.findAll();
        logger.info("Oracle(source): found {} Orders to sync", orders.size());
        syncToMySql(orders, "Orders");
        syncToSqlServer(orders, "Orders");
        Set<String> oids = orders.stream().map(Order::getOrderId).collect(Collectors.toSet());
        runCleanup(() -> cleanupMySqlOrders(oids), "cleanupMySqlOrders");
        runCleanup(() -> cleanupSqlServerOrders(oids), "cleanupSqlServerOrders");

        // OrderItems
        List<OrderItem> items = oracleOrderItemRepository.findAll();
        logger.info("Oracle(source): found {} OrderItems to sync", items.size());
        syncToMySql(items, "OrderItems");
        syncToSqlServer(items, "OrderItems");
        Set<String> itemKeys = items.stream().map(it -> it.getOrderId() + "|" + it.getProductId()).collect(Collectors.toSet());
        runCleanup(() -> cleanupMySqlOrderItems(itemKeys), "cleanupMySqlOrderItems");
        runCleanup(() -> cleanupSqlServerOrderItems(itemKeys), "cleanupSqlServerOrderItems");

        // Payments
        List<Payment> pays = oraclePaymentRepository.findAll();
        logger.info("Oracle(source): found {} Payments to sync", pays.size());
        syncToMySql(pays, "Payments");
        syncToSqlServer(pays, "Payments");
        Set<String> payIds = pays.stream().map(Payment::getPaymentId).collect(Collectors.toSet());
        runCleanup(() -> cleanupMySqlPayments(payIds), "cleanupMySqlPayments");
        runCleanup(() -> cleanupSqlServerPayments(payIds), "cleanupSqlServerPayments");

        // IdSequence
        List<IdSequence> seqs = oracleIdSequenceRepository.findAll();
        logger.info("Oracle(source): found {} IdSequence rows to sync", seqs.size());
        syncToMySql(seqs, "IdSequence");
        syncToSqlServer(seqs, "IdSequence");
        Set<String> keys = seqs.stream().map(IdSequence::getKey).collect(Collectors.toSet());
        runCleanup(() -> cleanupMySqlIdSequences(keys), "cleanupMySqlIdSequences");
        runCleanup(() -> cleanupSqlServerIdSequences(keys), "cleanupSqlServerIdSequences");
    }

    // --- Sync as source: SqlServer -> MySQL & Oracle ---
    private void syncFromSqlServer() {
        List<User> users = sqlServerUserRepository.findAll();
        logger.info("SqlServer(source): found {} Users to sync", users.size());
        syncToMySql(users, "Users");
        syncToOracle(users, "Users");
        Set<String> ids = users.stream().map(User::getUserId).collect(Collectors.toSet());
        runCleanup(() -> cleanupMySqlUsers(ids), "cleanupMySqlUsers");
        runCleanup(() -> cleanupOracleUsers(ids), "cleanupOracleUsers");

        List<Product> products = sqlServerProductRepository.findAll();
        logger.info("SqlServer(source): found {} Products to sync", products.size());
        syncToMySql(products, "Products");
        syncToOracle(products, "Products");
        Set<String> pids = products.stream().map(Product::getProductId).collect(Collectors.toSet());
        runCleanup(() -> cleanupMySqlProducts(pids), "cleanupMySqlProducts");
        runCleanup(() -> cleanupOracleProducts(pids), "cleanupOracleProducts");

        List<Inventory> invs = sqlServerInventoryRepository.findAll();
        logger.info("SqlServer(source): found {} Inventories to sync", invs.size());
        syncToMySql(invs, "Inventories");
        syncToOracle(invs, "Inventories");
        Set<String> invIds = invs.stream().map(Inventory::getProductId).collect(Collectors.toSet());
        runCleanup(() -> cleanupMySqlInventories(invIds), "cleanupMySqlInventories");
        runCleanup(() -> cleanupOracleInventories(invIds), "cleanupOracleInventories");

        List<Order> orders = sqlServerOrderRepository.findAll();
        logger.info("SqlServer(source): found {} Orders to sync", orders.size());
        syncToMySql(orders, "Orders");
        syncToOracle(orders, "Orders");
        Set<String> oids = orders.stream().map(Order::getOrderId).collect(Collectors.toSet());
        runCleanup(() -> cleanupMySqlOrders(oids), "cleanupMySqlOrders");
        runCleanup(() -> cleanupOracleOrders(oids), "cleanupOracleOrders");

        List<OrderItem> items = sqlServerOrderItemRepository.findAll();
        logger.info("SqlServer(source): found {} OrderItems to sync", items.size());
        syncToMySql(items, "OrderItems");
        syncToOracle(items, "OrderItems");
        Set<String> itemKeys = items.stream().map(it -> it.getOrderId() + "|" + it.getProductId()).collect(Collectors.toSet());
        runCleanup(() -> cleanupMySqlOrderItems(itemKeys), "cleanupMySqlOrderItems");
        runCleanup(() -> cleanupOracleOrderItems(itemKeys), "cleanupOracleOrderItems");

        List<Payment> pays = sqlServerPaymentRepository.findAll();
        logger.info("SqlServer(source): found {} Payments to sync", pays.size());
        syncToMySql(pays, "Payments");
        syncToOracle(pays, "Payments");
        Set<String> payIds = pays.stream().map(Payment::getPaymentId).collect(Collectors.toSet());
        runCleanup(() -> cleanupMySqlPayments(payIds), "cleanupMySqlPayments");
        runCleanup(() -> cleanupOraclePayments(payIds), "cleanupOraclePayments");

        List<IdSequence> seqs = sqlServerIdSequenceRepository.findAll();
        logger.info("SqlServer(source): found {} IdSequence rows to sync", seqs.size());
        syncToMySql(seqs, "IdSequence");
        syncToOracle(seqs, "IdSequence");
        Set<String> keys = seqs.stream().map(IdSequence::getKey).collect(Collectors.toSet());
        runCleanup(() -> cleanupMySqlIdSequences(keys), "cleanupMySqlIdSequences");
        runCleanup(() -> cleanupOracleIdSequences(keys), "cleanupOracleIdSequences");
    }

    // --- Sync as source: MySQL -> Oracle & SqlServer (existing behavior preserved) ---
    private void syncFromMySql() {
        // reuse existing methods that are already implemented for MySQL as source
        syncUsers();
        syncProducts();
        syncInventories();
        syncOrders();
        syncOrderItems();
        syncPayments();
        syncIdSequences();
    }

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

    // --- New: Sync to SqlServer (upsert target using SqlServer repositories) ---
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
                runSaveAllWithTimeout(() -> sqlServerOrderItemRepository.saveAll(itemsToSave), "SqlServer", "OrderItems", count);
                break;
            case "Payments":
                logger.info("SqlServer: scheduling save of {} Payments", count);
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
                runSaveAllWithTimeout(() -> sqlServerPaymentRepository.saveAll(paysToSave), "SqlServer", "Payments", count);
                break;
            case "IdSequence":
                logger.info("SqlServer: scheduling save of {} IdSequence rows", count);
                List<IdSequence> seqToSave = ((List<IdSequence>) payload).stream().map(s -> {
                    IdSequence ns = new IdSequence();
                    ns.setKey(s.getKey());
                    ns.setNextVal(s.getNextVal());
                    return ns;
                }).collect(Collectors.toList());
                runSaveAllWithTimeout(() -> sqlServerIdSequenceRepository.saveAll(seqToSave), "SqlServer", "IdSequence", count);
                break;
            default:
                logger.warn("SqlServer: unknown entity {}", entityName);
        }
    }

}
