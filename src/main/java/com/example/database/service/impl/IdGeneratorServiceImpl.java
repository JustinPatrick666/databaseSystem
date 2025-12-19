package com.example.database.service.impl;

import com.example.database.entity.IdSequence;
import com.example.database.repository.mysql.IdSequenceRepository;
import com.example.database.service.IdGeneratorService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Service
public class IdGeneratorServiceImpl implements IdGeneratorService {

    private final IdSequenceRepository seqRepo;

    @PersistenceContext(unitName = "mysqlEntityManagerFactory")
    private EntityManager em;

    public IdGeneratorServiceImpl(IdSequenceRepository seqRepo) {
        this.seqRepo = seqRepo;
    }

    @Override
    @Transactional("mysqlTransactionManager")
    public String generateProductId() {
        return generatePrefixedId("product", "p", 3);
    }

    @Override
    @Transactional("mysqlTransactionManager")
    public String generateUserId() {
        return generatePrefixedId("user", "u", 3);
    }

    @Override
    public String generateOrderId() {
        // timestamp-based id e.g., 20251218145048 + seq
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
        String ts = LocalDateTime.now().format(fmt);
        long seq = nextValWithLock("order");
        return ts + String.format("%03d", seq);
    }

    private String generatePrefixedId(String key, String prefix, int width) {
        long seq = nextValWithLock(key);
        return prefix + String.format("%0" + width + "d", seq);
    }

    private long nextValWithLock(String key) {
        // use EntityManager.find with PESSIMISTIC_WRITE to lock the row
        IdSequence seq = em.find(IdSequence.class, key, LockModeType.PESSIMISTIC_WRITE);
        if (seq == null) {
            seq = new IdSequence();
            seq.setKey(key);
            seq.setNextVal(2L);
            em.persist(seq);
            return 1L;
        }
        long val = seq.getNextVal();
        seq.setNextVal(val + 1);
        em.merge(seq);
        return val;
    }
}
