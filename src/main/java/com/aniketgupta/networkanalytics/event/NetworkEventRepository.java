package com.aniketgupta.networkanalytics.event;

import java.time.OffsetDateTime;

public interface NetworkEventRepository {

    int insertIfAbsent(NetworkEvent event);

    TowerMetrics summarize(String towerId, OffsetDateTime from, OffsetDateTime to);
}

