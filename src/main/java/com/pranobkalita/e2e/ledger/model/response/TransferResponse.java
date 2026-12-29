package com.pranobkalita.e2e.ledger.model.response;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TransferResponse(
        @JsonAlias({"journalEntryId", "id"}) UUID journalEntryId,
        String status,
        List<PostingResponse> postings
) {
}
