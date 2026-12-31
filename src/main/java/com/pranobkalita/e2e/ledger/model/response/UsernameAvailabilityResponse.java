package com.pranobkalita.e2e.ledger.model.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record UsernameAvailabilityResponse(
        String username,
        boolean available,
        String message
) {
}
