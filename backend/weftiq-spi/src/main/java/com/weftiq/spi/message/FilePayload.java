package com.weftiq.spi.message;

public record FilePayload(
        String url,
        String fileName,
        Long sizeBytes,
        String mimeType
) implements MessagePayload {
}
