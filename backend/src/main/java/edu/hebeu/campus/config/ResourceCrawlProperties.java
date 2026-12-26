package edu.hebeu.campus.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 课程资料库开源资源抓取配置，对应 campus.resource-crawl.*。
 *
 * @param enabled        是否启用定时抓取
 * @param githubToken    GitHub API Token（可选，提高 API 速率限制）
 * @param githubApiBase  GitHub API 地址（测试环境可指向本地伪服务）
 * @param requestTimeoutMs 单次外部请求超时（毫秒）
 * @param maxFileSize    单个附件最大字节数
 * @param maxItemsPerSource 单来源单次同步硬上限
 * @param uploaderId     抓取入库资料归属的系统上传者 ID（0 表示系统导入）
 */
@ConfigurationProperties(prefix = "campus.resource-crawl")
public record ResourceCrawlProperties(
        Boolean enabled,
        String githubToken,
        String githubApiBase,
        Integer requestTimeoutMs,
        Long maxFileSize,
        Integer maxItemsPerSource,
        Long uploaderId,
        Boolean allowPrivateNetwork) {

    public boolean enabledOrDefault() {
        return enabled == null || enabled;
    }

    public String githubTokenOrDefault() {
        return githubToken == null ? "" : githubToken.trim();
    }

    public String githubApiBaseOrDefault() {
        return trimSlash(githubApiBase == null || githubApiBase.isBlank() ? "https://api.github.com" : githubApiBase);
    }

    public int requestTimeoutMsOrDefault() {
        return requestTimeoutMs == null || requestTimeoutMs <= 0 ? 15000 : requestTimeoutMs;
    }

    public long maxFileSizeOrDefault() {
        return maxFileSize == null || maxFileSize <= 0 ? 20L * 1024 * 1024 : maxFileSize;
    }

    public int maxItemsPerSourceOrDefault() {
        return maxItemsPerSource == null || maxItemsPerSource <= 0 ? 10 : Math.min(maxItemsPerSource, 50);
    }

    public long uploaderIdOrDefault() {
        return uploaderId == null ? 0L : uploaderId;
    }

    public boolean allowPrivateNetworkOrDefault() {
        return allowPrivateNetwork != null && allowPrivateNetwork;
    }

    private static String trimSlash(String value) {
        String v = value.trim();
        return v.endsWith("/") ? v.substring(0, v.length() - 1) : v;
    }
}
