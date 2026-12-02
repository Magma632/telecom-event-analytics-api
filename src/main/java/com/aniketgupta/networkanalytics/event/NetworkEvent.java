package com.aniketgupta.networkanalytics.event;

import java.time.OffsetDateTime;

public record NetworkEvent(
        String eventId,
        String towerId,
        OffsetDateTime occurredAt,
        EventType eventType,
        Long latencyMs,
        Long bytesTransferred) {
}

