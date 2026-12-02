package com.vecv.snop.config;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

public final class JwtSecretKey {

    private JwtSecretKey() {
    }

    public static byte[] decode(String secret) {
        try {
            return Base64.getDecoder().decode(secret.trim());
        } catch (IllegalArgumentException notBase64) {
            return secret.getBytes(StandardCharsets.UTF_8);
        }
    }
}
