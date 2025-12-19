package com.example.database.repository.oracle;

import com.example.database.entity.IdSequence;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface OracleIdSequenceRepository extends JpaRepository<IdSequence, String> {
}

