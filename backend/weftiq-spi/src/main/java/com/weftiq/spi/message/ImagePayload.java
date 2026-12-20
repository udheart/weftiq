package com.weftiq.spi.message;

public record ImagePayload(
        String url,
        Integer width,
        Integer height,
        Long sizeBytes,
        String mimeType
) implements MessagePayload {
}
