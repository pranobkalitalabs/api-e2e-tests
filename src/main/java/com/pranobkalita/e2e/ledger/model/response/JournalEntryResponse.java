package com.pranobkalita.e2e.ledger.model.response;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record JournalEntryResponse(
        @JsonAlias({"id", "journalEntryId"}) UUID id,
        String status,
        UUID reversedEntryId,
        List<PostingResponse> postings
) {
}
