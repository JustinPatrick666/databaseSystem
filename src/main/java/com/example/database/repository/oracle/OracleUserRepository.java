package com.example.database.repository.oracle;

import com.example.database.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface OracleUserRepository extends JpaRepository<User, String> {
}

