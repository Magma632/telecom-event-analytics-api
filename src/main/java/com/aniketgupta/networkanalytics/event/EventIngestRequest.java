package com.aniketgupta.networkanalytics.event;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public record EventIngestRequest(
        @NotBlank @Size(max = 128) String eventId,
        @NotBlank @Size(max = 64) String towerId,
        @NotNull OffsetDateTime occurredAt,
        @NotNull EventType eventType,
        @PositiveOrZero Long latencyMs,
        @PositiveOrZero Long bytesTransferred) {

    public NetworkEvent toDomain() {
        return new NetworkEvent(eventId, towerId, occurredAt, eventType, latencyMs, bytesTransferred);
    }
}

