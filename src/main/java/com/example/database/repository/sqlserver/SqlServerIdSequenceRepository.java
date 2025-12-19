package com.example.database.repository.sqlserver;

import com.example.database.entity.IdSequence;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SqlServerIdSequenceRepository extends JpaRepository<IdSequence, String> {
}

