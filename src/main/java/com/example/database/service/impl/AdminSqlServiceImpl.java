package com.example.database.service.impl;

import com.example.database.controller.admin.dto.AdminSqlRequest;
import com.example.database.controller.admin.dto.AdminSqlResponse;
import com.example.database.service.AdminSqlService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.io.Reader;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.Base64;

@Service
public class AdminSqlServiceImpl implements AdminSqlService {

    private final DataSource mysqlDataSource;
    private final DataSource oracleDataSource;
    private final DataSource sqlServerDataSource;

    // safety limits
    private static final int MAX_ROWS = 2000;
    private static final int TIMEOUT_SECONDS = 10;

    public AdminSqlServiceImpl(@Qualifier("mysqlDataSource") DataSource mysqlDataSource,
                               @Qualifier("oracleDataSource") DataSource oracleDataSource,
                               @Qualifier("sqlServerDataSource") DataSource sqlServerDataSource) {
        this.mysqlDataSource = mysqlDataSource;
        this.oracleDataSource = oracleDataSource;
        this.sqlServerDataSource = sqlServerDataSource;
    }

    @Override
    public AdminSqlResponse execute(AdminSqlRequest req) throws Exception {
        String ds = req.getDatasource();
        String sql = req.getSql();
        if (sql == null || sql.isBlank()) throw new IllegalArgumentException("SQL is required");
        // basic validation: only allow SELECT statements
        String trimmed = sql.trim();
        if (!trimmed.regionMatches(true, 0, "SELECT", 0, 6)) {
            throw new IllegalArgumentException("Only SELECT statements are allowed");
        }
        DataSource target;
        if ("mysql".equalsIgnoreCase(ds)) target = mysqlDataSource;
        else if ("oracle".equalsIgnoreCase(ds)) target = oracleDataSource;
        else if ("sqlserver".equalsIgnoreCase(ds) || "sql-server".equalsIgnoreCase(ds)) target = sqlServerDataSource;
        else throw new IllegalArgumentException("Unknown datasource: " + ds);

        ExecutorService exec = Executors.newSingleThreadExecutor();
        try {
            Future<AdminSqlResponse> future = exec.submit(() -> runQuery(target, sql));
            return future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (TimeoutException te) {
            throw new RuntimeException("Query timed out after " + TIMEOUT_SECONDS + " seconds");
        } finally {
            exec.shutdownNow();
        }
    }

    private AdminSqlResponse runQuery(DataSource ds, String sql) throws SQLException {
        try (Connection conn = ds.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {
            ps.setFetchSize(200);
            try (ResultSet rs = ps.executeQuery()) {
                ResultSetMetaData md = rs.getMetaData();
                int colCount = md.getColumnCount();
                List<String> columns = new ArrayList<>(colCount);
                for (int i = 1; i <= colCount; i++) columns.add(md.getColumnLabel(i));

                List<Map<String, Object>> rows = new ArrayList<>();
                int rowCount = 0;
                while (rs.next() && rowCount < MAX_ROWS) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    for (int i = 1; i <= colCount; i++) {
                        Object val = rs.getObject(i);
                        Object norm = normalizeValue(val, rs, i);
                        row.put(columns.get(i - 1), norm);
                    }
                    rows.add(row);
                    rowCount++;
                }
                return new AdminSqlResponse(columns, rows);
            }
        }
    }

    // Normalize JDBC/driver-specific objects to JSON-serializable values
    private Object normalizeValue(Object val, ResultSet rs, int columnIndex) {
        try {
            if (val == null) return null;
            if (val instanceof Timestamp) return val.toString();
            if (val instanceof java.sql.Date) return val.toString();
            if (val instanceof java.sql.Time) return val.toString();
            if (val instanceof java.math.BigDecimal) {
                java.math.BigDecimal bd = (java.math.BigDecimal) val;
                if (bd.scale() == 0) return bd.longValue();
                return bd.doubleValue();
            }
            if (val instanceof Clob) {
                Clob clob = (Clob) val;
                try (Reader r = clob.getCharacterStream()) {
                    StringBuilder sb = new StringBuilder();
                    char[] buf = new char[2048];
                    int n;
                    while ((n = r.read(buf)) != -1) sb.append(buf, 0, n);
                    return sb.toString();
                } catch (Exception e) {
                    return clob.toString();
                }
            }
            if (val instanceof Blob) {
                Blob blob = (Blob) val;
                try {
                    int len = (int) Math.min(blob.length(), 1024 * 1024); // limit 1MB
                    byte[] data = blob.getBytes(1, len);
                    return Base64.getEncoder().encodeToString(data);
                } catch (Exception e) {
                    return "<BLOB>";
                }
            }
            // Handle Oracle driver TIMESTAMP/DATE types without direct dependency
            String className = val.getClass().getName();
            if (className.startsWith("oracle.sql.")) {
                // try timestampValue or dateValue
                try {
                    java.lang.reflect.Method m = val.getClass().getMethod("timestampValue");
                    Object ts = m.invoke(val);
                    if (ts instanceof Timestamp) return ts.toString();
                } catch (NoSuchMethodException ignored) { }
                try {
                    java.lang.reflect.Method m2 = val.getClass().getMethod("dateValue");
                    Object d = m2.invoke(val);
                    return d == null ? null : d.toString();
                } catch (NoSuchMethodException ignored) { }
                // fallback to toString
                return val.toString();
            }
            // Arrays
            if (val instanceof java.sql.Array) {
                java.sql.Array arr = (java.sql.Array) val;
                try {
                    Object[] objs = (Object[]) arr.getArray();
                    List<Object> list = new ArrayList<>();
                    for (Object o : objs) list.add(normalizeValue(o, rs, columnIndex));
                    return list;
                } catch (Exception e) {
                    return val.toString();
                }
            }
            // Default: rely on JDBC-provided toString, Date/Timestamp already handled
            return val;
        } catch (Throwable t) {
            return "<UNSERIALIZABLE>";
        }
    }
}
