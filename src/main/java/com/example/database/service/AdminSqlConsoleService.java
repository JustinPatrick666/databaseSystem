package com.example.database.service;

import com.example.database.controller.dto.QueryResult;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.io.Reader;
import java.sql.*;
import java.util.*;
import java.util.Base64;

@Service
public class AdminSqlConsoleService {

    private final DataSource mysqlDataSource;
    private final DataSource oracleDataSource;
    private final DataSource sqlServerDataSource;

    public AdminSqlConsoleService(@Qualifier("mysqlDataSource") DataSource mysqlDataSource,
                                  @Qualifier("oracleDataSource") DataSource oracleDataSource,
                                  @Qualifier("sqlServerDataSource") DataSource sqlServerDataSource) {
        this.mysqlDataSource = mysqlDataSource;
        this.oracleDataSource = oracleDataSource;
        this.sqlServerDataSource = sqlServerDataSource;
    }

    private DataSource choose(String source) {
        if (source == null) return mysqlDataSource;
        switch (source.toLowerCase(Locale.ROOT)) {
            case "mysql": return mysqlDataSource;
            case "oracle": return oracleDataSource;
            case "sqlserver": return sqlServerDataSource;
            default: return mysqlDataSource;
        }
    }

    public QueryResult executeQuery(String source, String sql, int maxRows) throws SQLException {
        if (sql == null || sql.trim().isEmpty()) throw new SQLException("empty sql");
        DataSource ds = choose(source);
        try (Connection conn = ds.getConnection();
             Statement stmt = conn.createStatement()) {
            if (maxRows > 0) stmt.setMaxRows(maxRows);
            boolean hasResultSet = stmt.execute(sql);
            if (!hasResultSet) {
                // return update count
                int updateCount = stmt.getUpdateCount();
                Map<String, Object> row = new HashMap<>();
                row.put("updateCount", updateCount);
                return new QueryResult(List.of("updateCount"), List.of(row));
            }
            try (ResultSet rs = stmt.getResultSet()) {
                ResultSetMetaData md = rs.getMetaData();
                int cols = md.getColumnCount();
                List<String> columns = new ArrayList<>();
                for (int i = 1; i <= cols; i++) columns.add(md.getColumnLabel(i));
                List<Map<String, Object>> rows = new ArrayList<>();
                int rowCount = 0;
                while (rs.next() && (maxRows <= 0 || rowCount < maxRows)) {
                    Map<String, Object> r = new LinkedHashMap<>();
                    for (int i = 1; i <= cols; i++) {
                        Object v = rs.getObject(i);
                        Object norm = normalizeValue(v, rs, i);
                        r.put(columns.get(i-1), norm);
                    }
                    rows.add(r);
                    rowCount++;
                }
                return new QueryResult(columns, rows);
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
                    int len = (int) Math.min(blob.length(), 1024 * 1024);
                    byte[] data = blob.getBytes(1, len);
                    return Base64.getEncoder().encodeToString(data);
                } catch (Exception e) {
                    return "<BLOB>";
                }
            }
            String className = val.getClass().getName();
            if (className.startsWith("oracle.sql.") || className.startsWith("oracle.jdbc.")) {
                // try to extract reasonable representation via reflection
                try {
                    java.lang.reflect.Method m = val.getClass().getMethod("timestampValue");
                    Object ts = m.invoke(val);
                    if (ts instanceof Timestamp) return ts.toString();
                } catch (Exception ignored) { }
                try {
                    java.lang.reflect.Method m2 = val.getClass().getMethod("dateValue");
                    Object d = m2.invoke(val);
                    if (d != null) return d.toString();
                } catch (Exception ignored) { }
                try {
                    java.lang.reflect.Method m3 = val.getClass().getMethod("stringValue");
                    Object s = m3.invoke(val);
                    if (s != null) return s.toString();
                } catch (Exception ignored) { }
                // fallback
                return val.toString();
            }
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
            return val;
        } catch (Throwable t) {
            return "<UNSERIALIZABLE>";
        }
    }
}
