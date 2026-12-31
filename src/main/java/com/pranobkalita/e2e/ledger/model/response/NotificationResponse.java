package com.pranobkalita.e2e.ledger.model.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record NotificationResponse(
        UUID id,
        String kind,
        String category,
        String title,
        String body,
        UUID referenceId,
        boolean read,
        Instant createdAt
) {
}
