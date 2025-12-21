package com.example.database.dto;

import java.time.Instant;

public class SyncEvent {
    private Instant happenedAt;
    private String source;
    private String target;
    private String entityName;
    private String action;
    private Integer count;
    private String details;

    public SyncEvent() {}

    public SyncEvent(Instant happenedAt, String source, String target, String entityName, String action, Integer count, String details) {
        this.happenedAt = happenedAt;
        this.source = source;
        this.target = target;
        this.entityName = entityName;
        this.action = action;
        this.count = count;
        this.details = details;
    }

    public Instant getHappenedAt() { return happenedAt; }
    public void setHappenedAt(Instant happenedAt) { this.happenedAt = happenedAt; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public String getTarget() { return target; }
    public void setTarget(String target) { this.target = target; }
    public String getEntityName() { return entityName; }
    public void setEntityName(String entityName) { this.entityName = entityName; }
    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }
    public Integer getCount() { return count; }
    public void setCount(Integer count) { this.count = count; }
    public String getDetails() { return details; }
    public void setDetails(String details) { this.details = details; }
}

