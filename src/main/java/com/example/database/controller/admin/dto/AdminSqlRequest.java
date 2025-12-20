package com.example.database.controller.admin.dto;

public class AdminSqlRequest {
    private String datasource; // mysql | oracle | sqlserver
    private String sql;

    public AdminSqlRequest() {}

    public String getDatasource() { return datasource; }
    public void setDatasource(String datasource) { this.datasource = datasource; }
    public String getSql() { return sql; }
    public void setSql(String sql) { this.sql = sql; }
}

