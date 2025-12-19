package com.example.database;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class DatabaseApplication {

    public static void main(String[] args) {

        SpringApplication.run(DatabaseApplication.class, args);
        System.out.println("数据库系统已经成功启动！");
    }

}
