package com.aniketgupta.networkanalytics.event;

import com.aniketgupta.networkanalytics.api.InvalidRequestException;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NetworkEventServiceTest {

    private final FakeRepository repository = new FakeRepository();
    private final NetworkEventService service = new NetworkEventService(repository);

    @Test
    void ingestReportsInsertedAndDuplicateCounts() {
        EventIngestRequest event = new EventIngestRequest(
                "event-1",
                "tower-1",
                OffsetDateTime.parse("2026-12-01T10:00:00Z"),
                EventType.CONNECTION_SUCCESS,
                null,
                null);

        IngestResponse response = service.ingest(new EventBatchRequest(List.of(event, event)));

        assertEquals(new IngestResponse(2, 1, 1), response);
        assertEquals(2, repository.insertCalls);
    }

    @Test
    void dataUsageEventsRequireByteCountsBeforeAnyWrites() {
        EventIngestRequest invalid = new EventIngestRequest(
                "event-2",
                "tower-1",
                OffsetDateTime.parse("2026-12-01T10:00:00Z"),
                EventType.DATA_USAGE,
                null,
                null);

        assertThrows(InvalidRequestException.class,
                () -> service.ingest(new EventBatchRequest(List.of(invalid))));
        assertEquals(0, repository.insertCalls);
    }

    @Test
    void metricsRejectAnEmptyOrReversedTimeWindow() {
        OffsetDateTime from = OffsetDateTime.parse("2026-12-01T11:00:00Z");
        OffsetDateTime to = OffsetDateTime.parse("2026-12-01T10:00:00Z");

        assertThrows(InvalidRequestException.class, () -> service.summarize("tower-1", from, to));
        assertEquals(0, repository.summaryCalls);
    }

    @Test
    void validMetricsRequestsReachTheRepository() {
        OffsetDateTime from = OffsetDateTime.parse("2026-12-01T10:00:00Z");
        OffsetDateTime to = OffsetDateTime.parse("2026-12-01T11:00:00Z");
        TowerMetrics actual = service.summarize("tower-1", from, to);

        assertEquals("tower-1", actual.towerId());
        assertEquals(from, actual.from());
        assertEquals(to, actual.to());
        assertEquals(1, repository.summaryCalls);
    }

    @Test
    void recentEventLimitMustStayWithinTheDocumentedBounds() {
        assertThrows(InvalidRequestException.class, () -> service.findRecent(0, null));
        assertThrows(InvalidRequestException.class, () -> service.findRecent(101, null));
        assertEquals(0, repository.recentCalls);
    }

    private static class FakeRepository implements NetworkEventRepository {
        private final Set<String> eventIds = new HashSet<>();
        private int insertCalls;
        private int summaryCalls;
        private int recentCalls;

        @Override
        public int insertIfAbsent(NetworkEvent event) {
            insertCalls++;
            return eventIds.add(event.eventId()) ? 1 : 0;
        }

        @Override
        public TowerMetrics summarize(String towerId, OffsetDateTime from, OffsetDateTime to) {
            summaryCalls++;
            return new TowerMetrics(towerId, 0, 0, 0, null, 0, from, to);
        }

        @Override
        public List<RecentEvent> findRecent(int limit, String towerId) {
            recentCalls++;
            return List.of();
        }
    }
}

