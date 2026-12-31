package com.pranobkalita.e2e.ledger.model.response;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PostingResponse(
        @JsonAlias({"id", "postingId"}) UUID id,
        UUID accountId,
        String endToEndId,
        @JsonAlias({"direction", "type"}) String direction,
        long amountMinor,
        String currency,
        Instant createdAt
) {
}
