package com.aniketgupta.networkanalytics.event;

import com.aniketgupta.networkanalytics.api.InvalidRequestException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

@Service
public class NetworkEventService {

    private final NetworkEventRepository repository;

    public NetworkEventService(NetworkEventRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public IngestResponse ingest(EventBatchRequest request) {
        request.events().forEach(this::validateEvent);

        int inserted = 0;
        for (EventIngestRequest event : request.events()) {
            inserted += repository.insertIfAbsent(event.toDomain());
        }

        int submitted = request.events().size();
        return new IngestResponse(submitted, inserted, submitted - inserted);
    }

    @Transactional(readOnly = true)
    public TowerMetrics summarize(String towerId, OffsetDateTime from, OffsetDateTime to) {
        if (towerId == null || towerId.isBlank()) {
            throw new InvalidRequestException("towerId must not be blank.");
        }
        if (from == null || to == null || !from.isBefore(to)) {
            throw new InvalidRequestException("from must be earlier than to.");
        }
        return repository.summarize(towerId, from, to);
    }

    @Transactional(readOnly = true)
    public List<RecentEvent> findRecent(int limit, String towerId) {
        if (limit < 1 || limit > 100) {
            throw new InvalidRequestException("limit must be between 1 and 100.");
        }
        String normalizedTowerId = towerId == null ? null : towerId.trim();
        if (normalizedTowerId != null && normalizedTowerId.isEmpty()) {
            throw new InvalidRequestException("towerId must not be blank.");
        }
        return repository.findRecent(limit, normalizedTowerId);
    }

    private void validateEvent(EventIngestRequest event) {
        if (event.eventType() == EventType.LATENCY_SAMPLE && event.latencyMs() == null) {
            throw new InvalidRequestException("LATENCY_SAMPLE events must include latencyMs.");
        }
        if (event.eventType() == EventType.DATA_USAGE && event.bytesTransferred() == null) {
            throw new InvalidRequestException("DATA_USAGE events must include bytesTransferred.");
        }
    }
}

