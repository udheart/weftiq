package com.weftiq.server.api;

import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.spi.storage.LoadedMedia;
import com.weftiq.spi.storage.MediaStorageProvider;
import com.weftiq.spi.storage.StoredMedia;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 坐席端媒体文件上传与公共只读访问接口。
 */
@RestController
@RequestMapping("/api/v1/media")
public class MediaController {

    private final MediaStorageProvider storageProvider;

    public MediaController(MediaStorageProvider storageProvider) {
        this.storageProvider = storageProvider;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public StoredMedia upload(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new WeftiqException(ErrorCode.BAD_REQUEST, "请选择要上传的文件");
        }
        try (InputStream in = file.getInputStream()) {
            return storageProvider.store(
                    file.getOriginalFilename(),
                    file.getContentType(),
                    in,
                    file.getSize()
            );
        } catch (IOException ex) {
            throw new IllegalStateException("读取上传文件流失败", ex);
        }
    }

    @CrossOrigin(originPatterns = "*")
    @GetMapping("/{year}/{month}/{fileName}")
    public ResponseEntity<InputStreamResource> download(
            @PathVariable("year") String year,
            @PathVariable("month") String month,
            @PathVariable("fileName") String fileName
    ) {
        String objectKey = year + "/" + month + "/" + fileName;
        LoadedMedia media = storageProvider.load(objectKey)
                .orElseThrow(() -> new WeftiqException(ErrorCode.MEDIA_NOT_FOUND));

        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Content-Type-Options", "nosniff");
        headers.setCacheControl(CacheControl.maxAge(1, TimeUnit.DAYS).cachePublic());
        headers.setContentLength(media.sizeBytes());
        headers.setContentType(MediaType.parseMediaType(media.mimeType()));
        if (!media.image()) {
            headers.setContentDisposition(ContentDisposition.attachment().filename(fileName).build());
        }
        return new ResponseEntity<>(new InputStreamResource(media.inputStream()), headers, HttpStatus.OK);
    }
}
