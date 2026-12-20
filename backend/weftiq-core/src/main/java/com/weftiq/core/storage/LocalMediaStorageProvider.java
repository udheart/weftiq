package com.weftiq.core.storage;

import com.weftiq.core.config.WeftiqProperties;
import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.spi.storage.LoadedMedia;
import com.weftiq.spi.storage.MediaStorageProvider;
import com.weftiq.spi.storage.StoredMedia;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 社区版默认本地磁盘媒体存储实现（白名单校验、大小上限控制与路径穿越防护）。
 */
public class LocalMediaStorageProvider implements MediaStorageProvider {

    private static final DateTimeFormatter MONTH_PATH_FORMAT = DateTimeFormatter.ofPattern("yyyy/MM");
    private static final Pattern SAFE_KEY_PATTERN = Pattern.compile("^\\d{4}/\\d{2}/[a-f0-9-]+\\.[a-z0-9]{1,8}$");

    private static final Map<String, String> IMAGE_EXT_MIME = Map.of(
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "png", "image/png",
            "gif", "image/gif",
            "webp", "image/webp"
    );

    private static final Map<String, String> FILE_EXT_MIME = Map.ofEntries(
            Map.entry("pdf", "application/pdf"),
            Map.entry("doc", "application/msword"),
            Map.entry("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            Map.entry("xls", "application/vnd.ms-excel"),
            Map.entry("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            Map.entry("ppt", "application/vnd.ms-powerpoint"),
            Map.entry("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
            Map.entry("txt", "text/plain; charset=utf-8"),
            Map.entry("csv", "text/csv; charset=utf-8"),
            Map.entry("md", "text/markdown; charset=utf-8"),
            Map.entry("zip", "application/zip")
    );

    private final Path baseDir;
    private final long maxBytes;

    public LocalMediaStorageProvider(WeftiqProperties properties) {
        this(
                properties.getStorage() != null ? properties.getStorage().getLocalDir() : "./data/uploads",
                properties.getStorage() != null ? properties.getStorage().getMaxFileSizeMb() : 10
        );
    }

    public LocalMediaStorageProvider(String localDir, int maxFileSizeMb) {
        String dir = localDir != null && !localDir.isBlank() ? localDir.trim() : "./data/uploads";
        this.baseDir = Path.of(dir).toAbsolutePath().normalize();
        this.maxBytes = Math.max(1, maxFileSizeMb) * 1024L * 1024L;
    }

    @Override
    public String getProviderId() {
        return "local";
    }

    @Override
    public StoredMedia store(String originalFileName, String mimeType, InputStream inputStream, long sizeBytes) {
        if (sizeBytes > maxBytes) {
            throw new WeftiqException(ErrorCode.MEDIA_TOO_LARGE, "单个文件不能超过 " + (maxBytes / 1024 / 1024) + " MB");
        }
        String safeFileName = sanitizeFileName(originalFileName);
        String ext = extractExtension(safeFileName);
        boolean isImage = IMAGE_EXT_MIME.containsKey(ext);
        String canonicalMime = isImage ? IMAGE_EXT_MIME.get(ext) : FILE_EXT_MIME.get(ext);
        if (canonicalMime == null) {
            throw new WeftiqException(ErrorCode.MEDIA_INVALID_TYPE, "不支持的文件格式: ." + (ext.isEmpty() ? "unknown" : ext));
        }

        String monthPrefix = LocalDate.now().format(MONTH_PATH_FORMAT);
        String objectKey = monthPrefix + "/" + UUID.randomUUID() + "." + ext;
        Path target = baseDir.resolve(objectKey).normalize();
        if (!target.startsWith(baseDir)) {
            throw new WeftiqException(ErrorCode.BAD_REQUEST, "非法存储路径");
        }

        long writtenBytes = 0L;
        try {
            Files.createDirectories(target.getParent());
            try (OutputStream out = Files.newOutputStream(target)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = inputStream.read(buffer)) != -1) {
                    writtenBytes += read;
                    if (writtenBytes > maxBytes) {
                        out.close();
                        Files.deleteIfExists(target);
                        throw new WeftiqException(ErrorCode.MEDIA_TOO_LARGE, "单个文件不能超过 " + (maxBytes / 1024 / 1024) + " MB");
                    }
                    out.write(buffer, 0, read);
                }
            }
            if (writtenBytes <= 0) {
                Files.deleteIfExists(target);
                throw new WeftiqException(ErrorCode.BAD_REQUEST, "上传文件不能为空");
            }
        } catch (WeftiqException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new IllegalStateException("保存上传文件失败", ex);
        }

        return new StoredMedia(objectKey, "/api/v1/media/" + objectKey, safeFileName, canonicalMime, writtenBytes, isImage);
    }

    @Override
    public Optional<LoadedMedia> load(String objectKey) {
        if (objectKey == null || !SAFE_KEY_PATTERN.matcher(objectKey).matches()) {
            return Optional.empty();
        }
        Path target = baseDir.resolve(objectKey).normalize();
        if (!target.startsWith(baseDir) || !Files.isRegularFile(target)) {
            return Optional.empty();
        }
        String ext = extractExtension(objectKey);
        boolean isImage = IMAGE_EXT_MIME.containsKey(ext);
        String mimeType = isImage
                ? IMAGE_EXT_MIME.get(ext)
                : FILE_EXT_MIME.getOrDefault(ext, "application/octet-stream");
        try {
            long size = Files.size(target);
            return Optional.of(new LoadedMedia(objectKey, mimeType, size, isImage, Files.newInputStream(target)));
        } catch (IOException ex) {
            return Optional.empty();
        }
    }

    private static String sanitizeFileName(String raw) {
        if (raw == null || raw.isBlank()) {
            return "file";
        }
        String cleaned = raw.replace('\\', '/');
        int slash = cleaned.lastIndexOf('/');
        if (slash >= 0) {
            cleaned = cleaned.substring(slash + 1);
        }
        cleaned = cleaned.trim();
        return cleaned.length() > 160 ? cleaned.substring(cleaned.length() - 160) : cleaned;
    }

    private static String extractExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
