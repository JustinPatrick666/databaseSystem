package com.example.database.dto;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public class SyncEvent {
    private String id;
    private Instant happenedAt;
    private String source;
    private String target;
    private String entityName;
    private String action;
    private Integer count;
    private String details;
    private boolean acknowledged = false;

    public SyncEvent() {
        this.id = UUID.randomUUID().toString();
    }

    public SyncEvent(Instant happenedAt, String source, String target, String entityName, String action, Integer count, String details) {
        this.id = UUID.randomUUID().toString();
        this.happenedAt = happenedAt;
        this.source = source;
        this.target = target;
        this.entityName = entityName;
        this.action = action;
        this.count = count;
        this.details = details;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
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
    public boolean isAcknowledged() { return acknowledged; }
    public void setAcknowledged(boolean acknowledged) { this.acknowledged = acknowledged; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        SyncEvent syncEvent = (SyncEvent) o;
        return Objects.equals(id, syncEvent.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
