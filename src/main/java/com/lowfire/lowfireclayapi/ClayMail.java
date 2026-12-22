package com.lowfire.clayapi.model;

import java.util.Map;
import java.util.UUID;

public record ClayMail(
        String txId,
        String sender,
        String recipient,
        String action,
        ClayPermission requiredPermission,
        long timeoutMs,
        Map<String, String> payload
) {
    public static ClayMail create(String sender, String recipient, String action,
                                  ClayPermission permission, long timeoutMs,
                                  Map<String, String> payload) {
        String id = "tx_" + UUID.randomUUID().toString().substring(0, 8);
        return new ClayMail(id, sender, recipient, action, permission, timeoutMs, payload);
    }
}