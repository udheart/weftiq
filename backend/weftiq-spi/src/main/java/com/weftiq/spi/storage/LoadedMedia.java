package com.weftiq.spi.storage;

import java.io.InputStream;

/**
 * 读取已持久化媒体文件时的流与元信息包装。
 */
public record LoadedMedia(
        String objectKey,
        String mimeType,
        long sizeBytes,
        boolean image,
        InputStream inputStream
) {
}
