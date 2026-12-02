package com.aniketgupta.networkanalytics.api;

import com.aniketgupta.networkanalytics.event.EventBatchRequest;
import com.aniketgupta.networkanalytics.event.IngestResponse;
import com.aniketgupta.networkanalytics.event.NetworkEventService;
import com.aniketgupta.networkanalytics.event.RecentEvent;
import com.aniketgupta.networkanalytics.event.TowerMetrics;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class EventController {

    private final NetworkEventService service;

    public EventController(NetworkEventService service) {
        this.service = service;
    }

    @PostMapping("/events")
    public ResponseEntity<IngestResponse> ingest(@Valid @RequestBody EventBatchRequest request) {
        return ResponseEntity.ok(service.ingest(request));
    }

    @GetMapping("/events")
    public List<RecentEvent> recentEvents(
            @RequestParam(defaultValue = "10") int limit,
            @RequestParam(required = false) String towerId) {
        return service.findRecent(limit, towerId);
    }

    @GetMapping("/metrics/towers/{towerId}")
    public TowerMetrics summarize(
            @PathVariable String towerId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to) {
        return service.summarize(towerId, from, to);
    }
}

