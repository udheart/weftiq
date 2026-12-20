package com.weftiq.spi.storage;

import java.io.InputStream;
import java.util.Optional;

/**
 * 富媒体文件存储扩展点（社区版默认本地磁盘存储，企业版可替换为 OSS / COS / MinIO 实现）。
 */
public interface MediaStorageProvider {

    String getProviderId();

    StoredMedia store(String originalFileName, String mimeType, InputStream inputStream, long sizeBytes);

    Optional<LoadedMedia> load(String objectKey);
}
