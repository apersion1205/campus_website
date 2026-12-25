package edu.hebeu.campus.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * MinIO 对象存储配置，对应 campus.minio.*。
 */
@ConfigurationProperties(prefix = "campus.minio")
public record MinioProperties(String endpoint, String accessKey, String secretKey, String bucket) {
}
