package com.example.database.controller.dto;

public class QueryRequest {
    private String source; // mysql | oracle | sqlserver
    private String sql;

    public QueryRequest() {}

    public QueryRequest(String source, String sql) {
        this.source = source;
        this.sql = sql;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getSql() {
        return sql;
    }

    public void setSql(String sql) {
        this.sql = sql;
    }
}

