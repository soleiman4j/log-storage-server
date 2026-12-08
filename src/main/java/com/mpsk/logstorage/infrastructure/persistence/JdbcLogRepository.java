package com.mpsk.logstorage.infrastructure.persistence;

import com.mpsk.logstorage.api.dto.LogResponse;
import com.mpsk.logstorage.application.port.LogEntryWithHash;
import com.mpsk.logstorage.domain.TimeRange;
import com.mpsk.logstorage.domain.exception.PartitionNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.time.ZoneOffset;
import java.util.List;

@Repository
public class JdbcLogRepository {

    private final JdbcTemplate jdbc;
    private final int batchSize;

    public JdbcLogRepository(JdbcTemplate jdbc, @Value("${logstorage.ingest.batch-size}") int batchSize) {
        if (batchSize <= 0) {
            throw new IllegalArgumentException("batch-size must be > 0");
        }
        this.jdbc = jdbc;
        this.batchSize = batchSize;
    }

    public void insertBatchWithHash(List<LogEntryWithHash> items) {
        if (items.isEmpty()) {
            return;
        }
        for (int start = 0; start < items.size(); start += batchSize) {
            int end = Math.min(start + batchSize, items.size());
            insertChunk(items.subList(start, end));
        }
    }

    private void insertChunk(List<LogEntryWithHash> chunk) {
        String sql = "INSERT INTO logs (server_id, ts, level, message, message_hash) " +
                "VALUES (?, ?, ?, ?, ?) " +
                "ON CONFLICT (server_id, ts, level, message_hash) DO NOTHING";

        try {
            jdbc.batchUpdate(sql, new BatchPreparedStatementSetter() {
                @Override
                public int getBatchSize() {
                    return chunk.size();
                }

                @Override
                public void setValues(PreparedStatement ps, int i) throws SQLException {
                    LogEntryWithHash item = chunk.get(i);
                    ps.setObject(1, item.entry().serverId(), Types.VARCHAR);
                    ps.setObject(2, item.entry().timestamp().atOffset(ZoneOffset.UTC),
                            Types.TIMESTAMP_WITH_TIMEZONE);
                    ps.setObject(3, item.entry().level().name(), Types.VARCHAR);
                    ps.setObject(4, item.entry().message(), Types.VARCHAR);
                    ps.setObject(5, item.hash(), Types.CHAR);
                }
            });
        } catch (DataIntegrityViolationException e) {
            if (isPartitionMissing(e)) {
                LogEntryWithHash first = chunk.getFirst();
                throw new PartitionNotFoundException(
                        first.entry().serverId(), first.entry().timestamp(), e);
            }
            throw e;
        }
    }

    private static boolean isPartitionMissing(Throwable e) {
        Throwable cause = e;
        while (cause != null) {
            if (cause instanceof SQLException sqlEx) {
                String sqlState = sqlEx.getSQLState();
                if ("23514".equals(sqlState)) return true;
                String msg = sqlEx.getMessage();
                if (msg != null && msg.contains("no partition of relation")) return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    public List<LogResponse> query(TimeRange range,
                                   String serverId,
                                   String level,
                                   String keyword,
                                   int limit) {
        StringBuilder sql = new StringBuilder(
                "SELECT id, server_id, ts, level, message FROM logs WHERE ts >= ? AND ts < ?");

        boolean hasServer = serverId != null && !serverId.isBlank();
        boolean hasLevel = level != null && !level.isBlank();
        boolean hasKeyword = keyword != null && !keyword.isBlank();

        if (hasServer) sql.append(" AND server_id = ?");
        if (hasLevel) sql.append(" AND level = ?");
        if (hasKeyword) sql.append(" AND message ILIKE ?");
        sql.append(" ORDER BY ts DESC, id DESC LIMIT ?");

        RowMapper<LogResponse> mapper = (rs, n) -> new LogResponse(
                rs.getLong("id"),
                rs.getString("server_id"),
                rs.getTimestamp("ts").toInstant(),
                rs.getString("level"),
                rs.getString("message")
        );

        return jdbc.query(sql.toString(), ps -> {
            int i = 1;
            ps.setObject(i++, range.from().atOffset(ZoneOffset.UTC),
                    Types.TIMESTAMP_WITH_TIMEZONE);
            ps.setObject(i++, range.to().atOffset(ZoneOffset.UTC),
                    Types.TIMESTAMP_WITH_TIMEZONE);
            if (hasServer) ps.setObject(i++, serverId, Types.VARCHAR);
            if (hasLevel) ps.setObject(i++, level.toUpperCase(), Types.VARCHAR);
            if (hasKeyword) ps.setObject(i++, "%" + keyword + "%", Types.VARCHAR);
            ps.setInt(i, limit);
        }, mapper);
    }
}