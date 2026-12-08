package com.mpsk.logstorage.domain.exception;

import java.time.Instant;

public class PartitionNotFoundException extends RuntimeException {
    private final String serverId;
    private final Instant timestamp;

    public PartitionNotFoundException(String serverId, Instant timestamp, Throwable cause) {
        super("No partition for serverId=" + serverId + ", ts=" + timestamp
                + ". The timestamp is outside the managed partition range. "
                + "See README for partition range configuration.", cause);
        this.serverId = serverId;
        this.timestamp = timestamp;
    }

    public String getServerId() { return serverId; }
    public Instant getTimestamp() { return timestamp; }
}