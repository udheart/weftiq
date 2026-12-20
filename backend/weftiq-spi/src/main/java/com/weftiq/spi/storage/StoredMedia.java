package com.weftiq.spi.storage;

/**
 * 已持久化媒体文件的元数据描述。
 */
public record StoredMedia(
        String objectKey,
        String url,
        String fileName,
        String mimeType,
        long sizeBytes,
        boolean image
) {
}
