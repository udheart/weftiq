package com.weftiq.spi.message;

public record VideoPayload(
        String url,
        String coverUrl,
        Integer durationSeconds,
        Long sizeBytes
) implements MessagePayload {
}
