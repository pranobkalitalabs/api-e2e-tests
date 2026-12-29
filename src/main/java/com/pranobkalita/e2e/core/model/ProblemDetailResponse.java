package com.pranobkalita.e2e.core.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Shared RFC 7807 Problem Detail error contract across services.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProblemDetailResponse(
        String type,
        String title,
        int status,
        String detail,
        String instance,
        String errorCode,
        String requestId
) {
}
