package com.example.database.service;

import com.example.database.controller.admin.dto.AdminSqlRequest;
import com.example.database.controller.admin.dto.AdminSqlResponse;
import javax.sql.DataSource;

public interface AdminSqlService {
    AdminSqlResponse execute(AdminSqlRequest req) throws Exception;
}

