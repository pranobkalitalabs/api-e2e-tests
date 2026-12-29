package com.pranobkalita.e2e.ledger.model.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PagedPostingsResponse(
        long totalElements,
        int totalPages,
        List<PostingResponse> postings
) {
}
