package com.aniketgupta.networkanalytics.event;

import java.time.OffsetDateTime;

public record TowerMetrics(
        String towerId,
        long eventCount,
        long connectionSuccesses,
        long connectionFailures,
        Double averageLatencyMs,
        long totalBytesTransferred,
        OffsetDateTime from,
        OffsetDateTime to) {
}

