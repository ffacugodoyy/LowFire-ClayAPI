package com.lowfire.clayapi.model;

import java.util.Map;

/**
 * Paquete rápido "fire and forget": no genera ACK, timeout ni dead-letter.
 */
public record ClayPackage(
        String sender,
        String recipient,
        String topic,
        Map<String, String> data
) {}