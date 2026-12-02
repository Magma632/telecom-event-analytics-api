package com.aniketgupta.networkanalytics.event;

import java.time.OffsetDateTime;
import java.util.List;

public interface NetworkEventRepository {

    int insertIfAbsent(NetworkEvent event);

    TowerMetrics summarize(String towerId, OffsetDateTime from, OffsetDateTime to);

    List<RecentEvent> findRecent(int limit, String towerId);
}

