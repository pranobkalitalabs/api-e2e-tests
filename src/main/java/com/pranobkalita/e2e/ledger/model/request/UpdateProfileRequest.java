package com.pranobkalita.e2e.ledger.model.request;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record UpdateProfileRequest(
        String fullName,
        String username,
        String dateOfBirth,
        String nationality
) {
}
