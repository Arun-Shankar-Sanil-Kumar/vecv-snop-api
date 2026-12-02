package com.vecv.snop.api.dto;

import java.util.List;

public final class IdentityDtos {

    private IdentityDtos() {
    }

    public record CurrentUser(
            String userId,
            String displayName,
            String dealerMemberId,
            String dealerCode,
            String dealerName,
            List<String> roles) {
    }
}
