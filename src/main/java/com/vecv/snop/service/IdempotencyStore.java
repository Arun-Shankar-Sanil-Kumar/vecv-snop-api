package com.vecv.snop.service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class IdempotencyStore {

    private final Map<String, Object> results = new ConcurrentHashMap<>();

    @SuppressWarnings("unchecked")
    public <T> T replay(String operation, String dealerId, String cycleId, String idempotencyKey, Class<T> type) {
        String key = key(operation, dealerId, cycleId, idempotencyKey);
        if (key == null) {
            return null;
        }
        Object prior = results.get(key);
        if (prior == null || !type.isInstance(prior)) {
            return null;
        }
        return (T) prior;
    }

    public <T> void remember(String operation, String dealerId, String cycleId, String idempotencyKey, T result) {
        String key = key(operation, dealerId, cycleId, idempotencyKey);
        if (key != null) {
            results.putIfAbsent(key, result);
        }
    }

    private static String key(String operation, String dealerId, String cycleId, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return null;
        }
        return operation + "|" + dealerId + "|" + cycleId + "|" + idempotencyKey;
    }
}
