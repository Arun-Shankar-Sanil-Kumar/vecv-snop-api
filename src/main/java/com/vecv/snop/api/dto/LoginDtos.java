package com.vecv.snop.api.dto;

import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import java.util.List;

public final class LoginDtos {

    private LoginDtos() {
    }

    public record LoginRequest(
            @NotBlank String username,
            @NotBlank String password) {
    }

    public record LoginResponse(
            String token,
            String tokenType,
            Instant expiresAt,
            String userId,
            String name,
            List<String> roles) {
    }
}
