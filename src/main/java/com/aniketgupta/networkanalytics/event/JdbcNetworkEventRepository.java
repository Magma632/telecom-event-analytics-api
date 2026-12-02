package com.aniketgupta.networkanalytics.event;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;

@Repository
public class JdbcNetworkEventRepository implements NetworkEventRepository {

    private static final String INSERT_IF_ABSENT = """
            INSERT INTO network_events (
                event_id, tower_id, event_type, occurred_at, latency_ms, bytes_transferred
            ) VALUES (?, ?, ?, ?, ?, ?)
            ON CONFLICT (event_id) DO NOTHING
            """;

    private static final String SUMMARIZE = """
            SELECT COUNT(*) AS event_count,
                   COUNT(*) FILTER (WHERE event_type = 'CONNECTION_SUCCESS') AS connection_successes,
                   COUNT(*) FILTER (WHERE event_type = 'CONNECTION_FAILURE') AS connection_failures,
                   AVG(latency_ms) AS average_latency_ms,
                   COALESCE(SUM(bytes_transferred), 0) AS total_bytes_transferred
            FROM network_events
            WHERE tower_id = ? AND occurred_at >= ? AND occurred_at < ?
            """;

    private static final String RECENT_ALL = """
            SELECT event_id, tower_id, event_type, occurred_at, latency_ms, bytes_transferred
            FROM network_events
            ORDER BY occurred_at DESC, event_id DESC
            LIMIT ?
            """;

    private static final String RECENT_BY_TOWER = """
            SELECT event_id, tower_id, event_type, occurred_at, latency_ms, bytes_transferred
            FROM network_events
            WHERE tower_id = ?
            ORDER BY occurred_at DESC, event_id DESC
            LIMIT ?
            """;

    private final JdbcTemplate jdbcTemplate;

    public JdbcNetworkEventRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public int insertIfAbsent(NetworkEvent event) {
        return jdbcTemplate.update(
                INSERT_IF_ABSENT,
                event.eventId(),
                event.towerId(),
                event.eventType().name(),
                event.occurredAt(),
                event.latencyMs(),
                event.bytesTransferred());
    }

    @Override
    public TowerMetrics summarize(String towerId, OffsetDateTime from, OffsetDateTime to) {
        return jdbcTemplate.queryForObject(SUMMARIZE, (resultSet, rowNumber) -> {
            Object average = resultSet.getObject("average_latency_ms");
            Double averageLatencyMs = average == null ? null : ((Number) average).doubleValue();
            return new TowerMetrics(
                    towerId,
                    resultSet.getLong("event_count"),
                    resultSet.getLong("connection_successes"),
                    resultSet.getLong("connection_failures"),
                    averageLatencyMs,
                    resultSet.getLong("total_bytes_transferred"),
                    from,
                    to);
        }, towerId, from, to);
    }

    @Override
    public List<RecentEvent> findRecent(int limit, String towerId) {
        if (towerId == null) {
            return jdbcTemplate.query(RECENT_ALL, (resultSet, rowNumber) -> new RecentEvent(
                    resultSet.getString("event_id"),
                    resultSet.getString("tower_id"),
                    resultSet.getObject("occurred_at", OffsetDateTime.class),
                    EventType.valueOf(resultSet.getString("event_type")),
                    resultSet.getObject("latency_ms", Long.class),
                    resultSet.getObject("bytes_transferred", Long.class)), limit);
        }
        return jdbcTemplate.query(RECENT_BY_TOWER, (resultSet, rowNumber) -> new RecentEvent(
                resultSet.getString("event_id"),
                resultSet.getString("tower_id"),
                resultSet.getObject("occurred_at", OffsetDateTime.class),
                EventType.valueOf(resultSet.getString("event_type")),
                resultSet.getObject("latency_ms", Long.class),
                resultSet.getObject("bytes_transferred", Long.class)), towerId, limit);
    }
}

