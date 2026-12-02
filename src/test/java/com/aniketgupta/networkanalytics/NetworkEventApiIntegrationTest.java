package com.aniketgupta.networkanalytics;

import com.aniketgupta.networkanalytics.event.EventBatchRequest;
import com.aniketgupta.networkanalytics.event.EventIngestRequest;
import com.aniketgupta.networkanalytics.event.EventType;
import com.aniketgupta.networkanalytics.event.IngestResponse;
import com.aniketgupta.networkanalytics.event.RecentEvent;
import com.aniketgupta.networkanalytics.event.TowerMetrics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class NetworkEventApiIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("network_analytics_test")
            .withUsername("test_user")
            .withPassword("test_password");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    TestRestTemplate restTemplate;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void clearEvents() {
        jdbcTemplate.update("DELETE FROM network_events");
    }

    @Test
    void ingestionIsIdempotentForRepeatedEventIds() {
        EventIngestRequest event = event(
                "retry-1", "tower-north-01", "2026-12-01T10:00:00Z", EventType.CONNECTION_SUCCESS, 40L, null);
        ResponseEntity<IngestResponse> response = restTemplate.postForEntity(
                "/api/v1/events", new EventBatchRequest(List.of(event, event)), IngestResponse.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(2, response.getBody().submitted());
        assertEquals(1, response.getBody().inserted());
        assertEquals(1, response.getBody().duplicates());
    }

    @Test
    void metricsAggregateCountsLatencyAndBytesWithinTheRequestedWindow() {
        List<EventIngestRequest> events = List.of(
                event("metric-1", "tower-north-01", "2026-12-01T10:00:00Z", EventType.CONNECTION_SUCCESS, 50L, null),
                event("metric-2", "tower-north-01", "2026-12-01T10:05:00Z", EventType.CONNECTION_FAILURE, null, null),
                event("metric-3", "tower-north-01", "2026-12-01T10:10:00Z", EventType.LATENCY_SAMPLE, 120L, null),
                event("metric-4", "tower-north-01", "2026-12-01T10:15:00Z", EventType.DATA_USAGE, null, 2048L),
                event("outside-window", "tower-north-01", "2026-12-01T11:00:00Z", EventType.CONNECTION_SUCCESS, null, null));
        restTemplate.postForEntity("/api/v1/events", new EventBatchRequest(events), IngestResponse.class);

        ResponseEntity<TowerMetrics> response = restTemplate.getForEntity(
                "/api/v1/metrics/towers/tower-north-01?from=2026-12-01T10:00:00Z&to=2026-12-01T11:00:00Z",
                TowerMetrics.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(4, response.getBody().eventCount());
        assertEquals(1, response.getBody().connectionSuccesses());
        assertEquals(1, response.getBody().connectionFailures());
        assertEquals(85.0, response.getBody().averageLatencyMs(), 0.001);
        assertEquals(2048, response.getBody().totalBytesTransferred());
    }

    @Test
    void validationRejectsBlankEventIds() {
        EventIngestRequest invalid = event(
                " ", "tower-north-01", "2026-12-01T10:00:00Z", EventType.CONNECTION_SUCCESS, null, null);

        ResponseEntity<String> response = restTemplate.postForEntity(
                "/api/v1/events", new EventBatchRequest(List.of(invalid)), String.class);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    }

    @Test
    void latencySamplesRequireLatencyValues() {
        EventIngestRequest invalid = event(
                "latency-missing", "tower-north-01", "2026-12-01T10:00:00Z", EventType.LATENCY_SAMPLE, null, null);

        ResponseEntity<String> response = restTemplate.postForEntity(
                "/api/v1/events", new EventBatchRequest(List.of(invalid)), String.class);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    }

    @Test
    void emptyMetricWindowsReturnZeroCountsAndNoAverage() {
        ResponseEntity<TowerMetrics> response = restTemplate.getForEntity(
                "/api/v1/metrics/towers/empty-tower?from=2026-12-01T10:00:00Z&to=2026-12-01T11:00:00Z",
                TowerMetrics.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(0, response.getBody().eventCount());
        assertEquals(0, response.getBody().totalBytesTransferred());
        assertNull(response.getBody().averageLatencyMs());
    }

    @Test
    void recentEventsAreReturnedNewestFirstForTheSelectedTower() {
        restTemplate.postForEntity("/api/v1/events", new EventBatchRequest(List.of(
                event("recent-1", "tower-north-01", "2026-12-01T10:00:00Z", EventType.CONNECTION_SUCCESS, null, null),
                event("recent-2", "tower-north-01", "2026-12-01T10:05:00Z", EventType.CONNECTION_FAILURE, null, null),
                event("other-tower", "tower-south-02", "2026-12-01T10:10:00Z", EventType.CONNECTION_SUCCESS, null, null))),
                IngestResponse.class);

        ResponseEntity<RecentEvent[]> response = restTemplate.getForEntity(
                "/api/v1/events?limit=5&towerId=tower-north-01", RecentEvent[].class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(2, response.getBody().length);
        assertEquals("recent-2", response.getBody()[0].eventId());
        assertEquals("recent-1", response.getBody()[1].eventId());
    }

    private EventIngestRequest event(
            String eventId,
            String towerId,
            String occurredAt,
            EventType eventType,
            Long latencyMs,
            Long bytesTransferred) {
        return new EventIngestRequest(
                eventId,
                towerId,
                OffsetDateTime.parse(occurredAt),
                eventType,
                latencyMs,
                bytesTransferred);
    }
}

