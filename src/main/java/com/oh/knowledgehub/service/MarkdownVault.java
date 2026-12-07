package com.oh.knowledgehub.service;

import com.oh.knowledgehub.config.KbProperties;
import io.minio.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

/**
 * Markdown 文件存储 — 双写 MySQL + MinIO
 *
 * <p>MySQL 的 content_md 是权威数据，MinIO 是镜像。
 * MinIO 写入失败仅记日志，不阻塞主流程。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MarkdownVault {

    private final KbProperties kbProperties;
    private MinioClient minioClient;

    /**
     * 把 Markdown 内容镜像写入 MinIO
     *
     * @param path    MinIO 路径，如 "personal/42/docs/123.md"
     * @param content Markdown 内容
     */
    public void mirrorToMinio(String path, String content) {
        try {
            ensureClient();
            byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(kbProperties.getMinio().getBucket())
                    .object(path)
                    .stream(new ByteArrayInputStream(bytes), bytes.length, -1)
                    .contentType("text/markdown; charset=utf-8")
                    .build());
            log.debug("Mirrored to MinIO: {}", path);
        } catch (Exception e) {
            // MinIO 写入失败不阻塞主流程
            log.warn("MinIO mirror failed for path {}, continuing: {}", path, e.getMessage());
        }
    }

    /**
     * 从 MinIO 读取 Markdown 文件
     */
    public String readFromMinio(String path) {
        try {
            ensureClient();
            byte[] bytes = minioClient.getObject(GetObjectArgs.builder()
                    .bucket(kbProperties.getMinio().getBucket())
                    .object(path)
                    .build()).readAllBytes();
            return new String(bytes, StandardCharsets.UTF_8);
        } catch (Exception e) {
            log.warn("MinIO read failed for path {}: {}", path, e.getMessage());
            return null;
        }
    }

    private void ensureClient() {
        if (minioClient == null) {
            KbProperties.Minio cfg = kbProperties.getMinio();
            this.minioClient = MinioClient.builder()
                    .endpoint(cfg.getEndpoint())
                    .credentials(cfg.getAccessKey(), cfg.getSecretKey())
                    .build();
        }
    }
}
