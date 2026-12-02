package com.aniketgupta.networkanalytics.event;

public record IngestResponse(int submitted, int inserted, int duplicates) {
}

