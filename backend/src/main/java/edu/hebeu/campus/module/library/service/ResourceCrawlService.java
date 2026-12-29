package edu.hebeu.campus.module.library.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.config.ResourceCrawlProperties;
import edu.hebeu.campus.module.library.dto.ResourceDtos.CrawlResult;
import edu.hebeu.campus.module.library.dto.ResourceDtos.ResourceSourceRequest;
import edu.hebeu.campus.module.library.dto.ResourceDtos.ResourceSourceView;
import edu.hebeu.campus.module.library.entity.ResourceSource;
import edu.hebeu.campus.module.library.mapper.ResourceSourceMapper;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 课程资料库开源资源抓取：
 * <ul>
 *   <li>GITHUB_REPO：抓取指定 GitHub 仓库中开放许可（MIT/Apache-2.0/CC-BY 等）的 Markdown 与 PDF 资料；</li>
 *   <li>GITHUB_SEARCH：按关键词搜索高星仓库，仅抓取开放许可仓库；</li>
 *   <li>URL：管理员配置的白名单直链（Markdown/PDF），抓取前校验 robots.txt 与地址安全性。</li>
 * </ul>
 * 定时增量同步（source_url 去重），单个来源/文件失败不影响其他任务。
 */
@Service
public class ResourceCrawlService {

    private static final Logger log = LoggerFactory.getLogger(ResourceCrawlService.class);
    private static final String UA = "Mozilla/5.0 (compatible; CampusWebsiteBot/1.0; +https://campus.example)";
    private static final Pattern REPO_PATTERN = Pattern.compile("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$");
    private static final Pattern H1_PATTERN = Pattern.compile("(?m)^#\\s+(.+?)\\s*#*\\s*$");
    /** Markdown 文件开头的 YAML front matter（如 VuePress/VitePress 文档的 --- 元数据块） */
    private static final Pattern FRONT_MATTER_PATTERN =
            Pattern.compile("\\A\\uFEFF?---\\s*\\r?\\n(.*?)\\r?\\n(?:---|\\.\\.\\.)\\s*(?:\\r?\\n|\\z)", Pattern.DOTALL);
    private static final Pattern FRONT_MATTER_TITLE_PATTERN = Pattern.compile("(?m)^title\\s*:\\s*(.+?)\\s*$");
    private static final Set<String> ALLOWED_LICENSES = Set.of(
            "MIT", "APACHE-2.0", "BSD-2-CLAUSE", "BSD-3-CLAUSE", "ISC", "MPL-2.0",
            "CC0-1.0", "CC-BY-4.0", "CC-BY-SA-4.0", "UNLICENSE");
    private static final Set<String> SKIP_PATH_PARTS = Set.of(
            "node_modules", ".git", "target", "dist", "build", "vendor", "translations");
    private static final Pattern CJK_PATTERN = Pattern.compile("[\\u4e00-\\u9fff]");
    private static final Pattern LATIN_PATTERN = Pattern.compile("[A-Za-z]");
    private static final Pattern MD_LINK_PATTERN = Pattern.compile("\\[[^\\]]*\\]\\(https?://[^)]+\\)");
    private static final Pattern BARE_URL_LINE_PATTERN = Pattern.compile("^<?https?://\\S+>?$");
    /** 中文内容的汉字数量下限 */
    private static final int MIN_CHINESE_CHARS = 200;
    /** 可读文章正文长度下限（过滤纯目录/清单） */
    private static final int MIN_ARTICLE_CHARS = 500;
    /** 汉字在字母类字符中的占比下限（过滤中英混排的英文文档） */
    private static final int MIN_CHINESE_RATIO_PERCENT = 20;
    /** 每个仓库单次最多尝试下载的文件数，避免对英文仓库大量消耗 GitHub API 配额 */
    private static final int MAX_REPO_ATTEMPTS = 24;
    private static final int MAX_MARKDOWN_BYTES = 300_000;
    private static final int MAX_MARKDOWN_CHARS = 48_000;
    private static final int MAX_CONTENT_CHARS = 50_000;

    private final ResourceSourceMapper sourceMapper;
    private final ResourceMaterialWriter writer;
    private final ObjectMapper objectMapper;
    private final ResourceCrawlProperties properties;
    private final HttpClient httpClient;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public ResourceCrawlService(ResourceSourceMapper sourceMapper,
                                ResourceMaterialWriter writer,
                                ObjectMapper objectMapper,
                                ResourceCrawlProperties properties) {
        this.sourceMapper = sourceMapper;
        this.writer = writer;
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.requestTimeoutMsOrDefault()))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    // ---------- 来源管理 ----------

    public List<ResourceSourceView> listSources() {
        return sourceMapper.selectList(Wrappers.<ResourceSource>lambdaQuery()
                        .orderByAsc(ResourceSource::getId))
                .stream().map(ResourceCrawlService::toView).toList();
    }

    public ResourceSourceView createSource(ResourceSourceRequest request) {
        validateSourceRequest(request);
        String target = request.target().trim();
        if (sourceMapper.selectCount(Wrappers.<ResourceSource>lambdaQuery()
                .eq(ResourceSource::getSourceType, request.sourceType())
                .eq(ResourceSource::getTarget, target)) > 0) {
            throw new BusinessException(ErrorCode.CONFLICT, "相同类型与目标的来源已存在");
        }
        ResourceSource source = new ResourceSource();
        applySourceRequest(source, request);
        sourceMapper.insert(source);
        return toView(source);
    }

    public ResourceSourceView updateSource(Long id, ResourceSourceRequest request) {
        ResourceSource source = requireSource(id);
        validateSourceRequest(request);
        String target = request.target().trim();
        if (sourceMapper.selectCount(Wrappers.<ResourceSource>lambdaQuery()
                .eq(ResourceSource::getSourceType, request.sourceType())
                .eq(ResourceSource::getTarget, target)
                .ne(ResourceSource::getId, id)) > 0) {
            throw new BusinessException(ErrorCode.CONFLICT, "相同类型与目标的来源已存在");
        }
        applySourceRequest(source, request);
        sourceMapper.updateById(source);
        return toView(source);
    }

    public void deleteSource(Long id) {
        requireSource(id);
        sourceMapper.deleteById(id);
    }

    private void applySourceRequest(ResourceSource source, ResourceSourceRequest request) {
        source.setName(request.name().trim());
        source.setSourceType(request.sourceType());
        source.setTarget(request.target().trim());
        source.setLicense(request.license() == null || request.license().isBlank() ? null : request.license().trim());
        source.setEnabled(Boolean.FALSE.equals(request.enabled()) ? 0 : 1);
        source.setAutoApprove(Boolean.FALSE.equals(request.autoApprove()) ? 0 : 1);
        int maxItems = request.maxItems() == null ? 6 : request.maxItems();
        source.setMaxItems(Math.max(1, Math.min(maxItems, properties.maxItemsPerSourceOrDefault())));
    }

    private void validateSourceRequest(ResourceSourceRequest request) {
        String target = request.target().trim();
        switch (request.sourceType()) {
            case "GITHUB_REPO" -> {
                if (!REPO_PATTERN.matcher(target).matches()) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "GitHub 仓库格式应为 owner/repo");
                }
            }
            case "GITHUB_SEARCH" -> {
                if (target.isBlank()) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "搜索关键词不能为空");
                }
            }
            case "URL" -> {
                URI uri;
                try {
                    uri = URI.create(target);
                } catch (Exception ex) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "URL 格式不合法");
                }
                String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
                if (!(scheme.equals("http") || scheme.equals("https")) || uri.getHost() == null) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "URL 必须为 http/https 直链");
                }
            }
            default -> throw new BusinessException(ErrorCode.BAD_REQUEST, "来源类型不合法");
        }
    }

    private ResourceSource requireSource(Long id) {
        ResourceSource source = sourceMapper.selectById(id);
        if (source == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "抓取来源不存在");
        }
        return source;
    }

    private static ResourceSourceView toView(ResourceSource s) {
        return new ResourceSourceView(s.getId(), s.getName(), s.getSourceType(), s.getTarget(), s.getLicense(),
                s.getEnabled(), s.getAutoApprove(), s.getMaxItems(), s.getLastSyncAt(), s.getLastResult(),
                s.getCreatedAt(), s.getUpdatedAt());
    }

    // ---------- 定时 / 手动抓取 ----------

    @Scheduled(fixedDelayString = "${campus.resource-crawl.interval-ms:21600000}",
            initialDelayString = "${campus.resource-crawl.initial-delay-ms:180000}")
    public void scheduledCrawl() {
        if (!properties.enabledOrDefault() || running.get()) {
            return;
        }
        try {
            CrawlResult result = crawlAllInternal(false);
            log.info("定时同步开源学习资源完成：来源 {} 个，新增 {} 条，跳过 {}，失败 {}",
                    result.sources(), result.created(), result.skipped(), result.failed());
        } catch (Exception ex) {
            log.warn("定时同步开源学习资源失败: {}", ex.getMessage());
        }
    }

    /**
     * 立即抓取全部启用的来源。
     */
    public CrawlResult crawlAll() {
        return crawlAllInternal(true);
    }

    /**
     * 立即抓取指定来源（即使已停用也允许管理员手动触发）。
     */
    public CrawlResult crawlOne(Long id) {
        ResourceSource source = requireSource(id);
        if (!running.compareAndSet(false, true)) {
            throw new BusinessException(ErrorCode.ILLEGAL_STATE, "抓取任务正在进行中，请稍后再试");
        }
        try {
            Counter counter = new Counter();
            String message = crawlSourceSafely(source, counter);
            return new CrawlResult(1, counter.created, counter.skipped, counter.failed, List.of(source.getName() + "：" + message));
        } finally {
            running.set(false);
        }
    }

    private CrawlResult crawlAllInternal(boolean throwIfRunning) {
        if (!running.compareAndSet(false, true)) {
            if (throwIfRunning) {
                throw new BusinessException(ErrorCode.ILLEGAL_STATE, "抓取任务正在进行中，请稍后再试");
            }
            return new CrawlResult(0, 0, 0, 0, List.of());
        }
        try {
            List<ResourceSource> sources = sourceMapper.selectList(Wrappers.<ResourceSource>lambdaQuery()
                    .eq(ResourceSource::getEnabled, 1).orderByAsc(ResourceSource::getId));
            Counter total = new Counter();
            List<String> details = new ArrayList<>();
            for (ResourceSource source : sources) {
                Counter counter = new Counter();
                String message = crawlSourceSafely(source, counter);
                total.created += counter.created;
                total.skipped += counter.skipped;
                total.failed += counter.failed;
                details.add(source.getName() + "：" + message);
            }
            return new CrawlResult(sources.size(), total.created, total.skipped, total.failed, details);
        } finally {
            running.set(false);
        }
    }

    private String crawlSourceSafely(ResourceSource source, Counter counter) {
        String message;
        try {
            int limit = Math.min(source.getMaxItems() == null ? 6 : source.getMaxItems(),
                    properties.maxItemsPerSourceOrDefault());
            switch (source.getSourceType()) {
                case "GITHUB_REPO" -> crawlGithubInfo(source.getTarget().trim(), source, limit, counter);
                case "GITHUB_SEARCH" -> crawlGithubSearch(source.getTarget().trim(), source, limit, counter);
                case "URL" -> crawlDirectUrl(source.getTarget().trim(), source, counter);
                default -> throw new CrawlException("未知来源类型: " + source.getSourceType());
            }
            message = "新增 " + counter.created + "，跳过 " + counter.skipped + "，失败 " + counter.failed;
        } catch (Exception ex) {
            counter.failed++;
            message = "同步失败：" + (ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage());
            log.warn("抓取来源「{}」失败: {}", source.getName(), ex.getMessage());
        }
        source.setLastSyncAt(LocalDateTime.now());
        source.setLastResult(truncate(message, 1000));
        if (source.getId() != null) {
            sourceMapper.updateById(source);
        }
        return message;
    }

    // ---------- GitHub ----------

    private void crawlGithubSearch(String query, ResourceSource source, int limit, Counter counter) throws Exception {
        String path = "/search/repositories?q=" + urlEncode(query) + "&sort=stars&order=desc&per_page="
                + Math.max(1, Math.min(limit, 20));
        JsonNode result = apiGet(path);
        JsonNode items = result.path("items");
        if (!items.isArray() || items.isEmpty()) {
            throw new CrawlException("GitHub 搜索未返回仓库");
        }
        for (JsonNode repo : items) {
            if (counter.created >= limit) {
                break;
            }
            String fullName = repo.path("full_name").asText("");
            String license = allowedLicense(repo);
            if (fullName.isBlank() || license == null || repo.path("archived").asBoolean(false)) {
                counter.skipped++;
                continue;
            }
            try {
                crawlGithubTree(fullName, repo.path("default_branch").asText("main"), license, source, limit, counter);
            } catch (Exception ex) {
                counter.failed++;
                log.warn("抓取仓库 {} 失败: {}", fullName, ex.getMessage());
            }
        }
    }

    private void crawlGithubInfo(String repo, ResourceSource source, int limit, Counter counter) throws Exception {
        if (!REPO_PATTERN.matcher(repo).matches()) {
            throw new CrawlException("GitHub 仓库格式应为 owner/repo");
        }
        JsonNode info = apiGet("/repos/" + repo);
        if (info.path("archived").asBoolean(false)) {
            counter.skipped++;
            return;
        }
        String license = allowedLicense(info);
        if (license == null) {
            throw new CrawlException("仓库许可证不在开放许可白名单内，已跳过");
        }
        crawlGithubTree(repo, info.path("default_branch").asText("main"), license, source, limit, counter);
    }

    private String allowedLicense(JsonNode repo) {
        JsonNode licenseNode = repo.path("license");
        String spdx = licenseNode.path("spdx_id").asText("").trim();
        if (spdx.isEmpty() || "NOASSERTION".equalsIgnoreCase(spdx)) {
            return null;
        }
        String normalized = spdx.toUpperCase(Locale.ROOT);
        return ALLOWED_LICENSES.contains(normalized) ? normalized : null;
    }

    private void crawlGithubTree(String repo, String branch, String license, ResourceSource source,
                                 int limit, Counter counter) throws Exception {
        String treePath = "/repos/" + repo + "/git/trees/" + encodeSegment(branch) + "?recursive=1";
        JsonNode tree = apiGet(treePath).path("tree");
        if (!tree.isArray()) {
            throw new CrawlException("仓库文件树为空");
        }
        List<FileCandidate> candidates = new ArrayList<>();
        for (JsonNode node : tree) {
            if (!"blob".equals(node.path("type").asText())) {
                continue;
            }
            String path = node.path("path").asText("");
            String lower = path.toLowerCase(Locale.ROOT);
            boolean markdown = lower.endsWith(".md") || lower.endsWith(".markdown");
            boolean pdf = lower.endsWith(".pdf");
            if (!markdown && !pdf) {
                continue;
            }
            if (isSkippedPath(path)) {
                continue;
            }
            long size = node.path("size").asLong(0);
            if (pdf && size > properties.maxFileSizeOrDefault()) {
                continue;
            }
            if (markdown && size > MAX_MARKDOWN_BYTES) {
                continue;
            }
            String sha = node.path("sha").asText("");
            if (sha.isBlank()) {
                continue;
            }
            candidates.add(new FileCandidate(path, sha, markdown ? "md" : "pdf", size));
        }
        candidates.sort(Comparator.comparingInt((FileCandidate c) -> pathPriority(c.path))
                .thenComparingInt(c -> c.path.length())
                .thenComparing(c -> c.path));
        int attempted = 0;
        for (FileCandidate candidate : candidates) {
            if (counter.created >= limit || attempted >= MAX_REPO_ATTEMPTS) {
                break;
            }
            try {
                String sourceUrl = "https://github.com/" + repo + "/blob/" + encodeSegment(branch) + "/"
                        + encodePath(candidate.path);
                if (writer.existsBySourceUrl(sourceUrl)) {
                    counter.skipped++;
                    continue;
                }
                attempted++;
                // 通过 GitHub Git Blobs API 下载文件内容（raw.githubusercontent.com 在部分网络环境不可达）
                byte[] bytes = fetchBlob(repo, candidate.sha);
                if (bytes.length > properties.maxFileSizeOrDefault()) {
                    throw new CrawlException("文件超过大小限制");
                }
                boolean saved;
                if ("md".equals(candidate.kind)) {
                    String rawText = new String(bytes, StandardCharsets.UTF_8);
                    String text = stripFrontMatter(rawText);
                    // 仅保留中文、有实质内容的技术文章/科普文章，过滤英文文档与纯书单/链接列表
                    if (!isUsableChineseArticle(text)) {
                        counter.skipped++;
                        continue;
                    }
                    String fmTitle = extractFrontMatterTitle(rawText);
                    String title = extractTitle(text, fmTitle != null ? fmTitle : fallbackTitle(candidate.path));
                    String content = withAttribution(text, repo, sourceUrl, license);
                    saved = writer.saveMarkdown(title, content, sourceUrl, repo, license, approved(source)) != null;
                } else {
                    if (!isUsableChinesePdf(bytes, candidate.path)) {
                        counter.skipped++;
                        continue;
                    }
                    saved = writer.savePdf(fileName(candidate.path), bytes, sourceUrl, repo, license,
                            approved(source)) != null;
                }
                if (saved) {
                    counter.created++;
                } else {
                    counter.skipped++;
                }
            } catch (Exception ex) {
                counter.failed++;
                log.warn("抓取文件 {}/{} 失败: {}", repo, candidate.path, ex.getMessage());
            }
        }
    }

    private static boolean isSkippedPath(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        for (String part : lower.split("/")) {
            if (SKIP_PATH_PARTS.contains(part)) {
                return true;
            }
        }
        return lower.contains(".min.") || lower.endsWith("license.md") || lower.endsWith("contributing.md")
                || lower.endsWith("code_of_conduct.md") || lower.endsWith("changelog.md");
    }

    private static int pathPriority(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        boolean chineseName = CJK_PATTERN.matcher(path).find();
        if (chineseName) {
            return 0;
        }
        if (lower.equals("readme.md")) {
            return 1;
        }
        if (lower.startsWith("docs/") || lower.contains("/docs/")) {
            return 2;
        }
        if (lower.endsWith("readme.md")) {
            return 3;
        }
        return 4;
    }

    // ---------- 白名单直链 ----------

    private void crawlDirectUrl(String rawUrl, ResourceSource source, Counter counter) throws Exception {
        URI uri = UrlSafety.validatePublicHttpUrl(rawUrl, properties.allowPrivateNetworkOrDefault());
        if (!robotsAllows(uri)) {
            throw new CrawlException("robots.txt 不允许抓取该地址");
        }
        Response resp = fetch(uri.toString(), properties.maxFileSizeOrDefault(), 3, true);
        if (resp.status >= 400) {
            throw new CrawlException("下载失败（HTTP " + resp.status + "）");
        }
        URI finalUri = resp.finalUri;
        String path = finalUri.getPath() == null ? "" : finalUri.getPath();
        String lower = path.toLowerCase(Locale.ROOT);
        String contentType = resp.contentType == null ? "" : resp.contentType.toLowerCase(Locale.ROOT);
        boolean isMarkdown = lower.endsWith(".md") || lower.endsWith(".markdown") || contentType.contains("markdown");
        boolean isPdfFile = lower.endsWith(".pdf") || contentType.contains("application/pdf");
        if (!isMarkdown && !isPdfFile) {
            throw new CrawlException("仅支持 Markdown 或 PDF 直链");
        }
        String sourceUrl = finalUri.toString();
        if (writer.existsBySourceUrl(sourceUrl)) {
            counter.skipped++;
            return;
        }
        String host = finalUri.getHost();
        String sourceName = source.getName() == null || source.getName().isBlank() ? host : source.getName();
        if (isMarkdown) {
            String rawText = new String(resp.body, StandardCharsets.UTF_8);
            String text = stripFrontMatter(rawText);
            if (contentType.contains("text/html") || !isUsableChineseArticle(text)) {
                counter.skipped++;
                return;
            }
            String fmTitle = extractFrontMatterTitle(rawText);
            String title = extractTitle(text, fmTitle != null ? fmTitle : fallbackTitle(path));
            String content = withAttribution(text, sourceName, sourceUrl, source.getLicense());
            Long id = writer.saveMarkdown(title, content, sourceUrl, sourceName, source.getLicense(), approved(source));
            if (id == null) {
                counter.skipped++;
            } else {
                counter.created++;
            }
        } else {
            if (!isUsableChinesePdf(resp.body, path)) {
                counter.skipped++;
                return;
            }
            Long id = writer.savePdf(fileName(path), resp.body, sourceUrl, sourceName, source.getLicense(), approved(source));
            if (id == null) {
                counter.skipped++;
            } else {
                counter.created++;
            }
        }
    }

    private boolean robotsAllows(URI uri) {
        try {
            String robotsUrl = uri.getScheme() + "://" + uri.getAuthority() + "/robots.txt";
            Response resp = fetch(robotsUrl, 64 * 1024, 2, true);
            if (resp.status == 404 || resp.status >= 500) {
                return true;
            }
            if (resp.status >= 400) {
                return false;
            }
            String robots = new String(resp.body, StandardCharsets.UTF_8);
            String path = uri.getRawPath() == null || uri.getRawPath().isEmpty() ? "/" : uri.getRawPath();
            return isPathAllowedByRobots(robots, path);
        } catch (Exception ex) {
            // robots.txt 无法获取时不阻断后续请求（后续下载同样受 URL 安全校验约束）
            return true;
        }
    }

    static boolean isPathAllowedByRobots(String robots, String path) {
        Map<String, List<String>> rules = new LinkedHashMap<>();
        List<String> currentAgents = new ArrayList<>();
        boolean readingRules = false;
        for (String rawLine : robots.split("\\R")) {
            String line = rawLine;
            int hash = line.indexOf('#');
            if (hash >= 0) {
                line = line.substring(0, hash);
            }
            line = line.trim();
            if (line.isEmpty()) {
                continue;
            }
            int colon = line.indexOf(':');
            if (colon <= 0) {
                continue;
            }
            String key = line.substring(0, colon).trim().toLowerCase(Locale.ROOT);
            String value = line.substring(colon + 1).trim();
            if (key.equals("user-agent")) {
                if (readingRules) {
                    currentAgents = new ArrayList<>();
                    readingRules = false;
                }
                currentAgents.add(value.toLowerCase(Locale.ROOT));
            } else if (key.equals("disallow") && !currentAgents.isEmpty()) {
                readingRules = true;
                if (!value.isEmpty()) {
                    for (String agent : currentAgents) {
                        rules.computeIfAbsent(agent, k -> new ArrayList<>()).add(value);
                    }
                }
            } else if (key.equals("allow") && !currentAgents.isEmpty()) {
                readingRules = true;
            }
        }
        List<String> disallows = rules.get("campuswebsitebot");
        if (disallows == null) {
            disallows = rules.get("*");
        }
        if (disallows == null) {
            return true;
        }
        for (String prefix : disallows) {
            if (path.startsWith(prefix)) {
                return false;
            }
        }
        return true;
    }

    // ---------- HTTP 辅助 ----------

    private JsonNode apiGet(String path) throws Exception {
        return apiGet(path, 5 * 1024 * 1024);
    }

    private JsonNode apiGet(String path, long maxBytes) throws Exception {
        String url = properties.githubApiBaseOrDefault() + path;
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMillis(properties.requestTimeoutMsOrDefault()))
                .header("User-Agent", UA)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .GET();
        String token = properties.githubTokenOrDefault();
        if (!token.isEmpty()) {
            builder.header("Authorization", "Bearer " + token);
        }
        Response resp = send(builder.build(), maxBytes, URI.create(url), false);
        if (resp.status == 403 || resp.status == 429) {
            throw new CrawlException("GitHub API 触发限流（HTTP " + resp.status + "），请稍后重试或配置 CAMPUS_RESOURCE_CRAWL_GITHUB_TOKEN");
        }
        if (resp.status >= 400) {
            throw new CrawlException("GitHub API 请求失败（HTTP " + resp.status + "）");
        }
        try {
            return objectMapper.readTree(resp.body);
        } catch (IOException ex) {
            throw new CrawlException("GitHub API 响应解析失败");
        }
    }

    /**
     * 通过 /repos/{repo}/git/blobs/{sha} 获取文件内容（base64 编码），避免依赖 raw.githubusercontent.com。
     */
    private byte[] fetchBlob(String repo, String sha) throws Exception {
        long maxEncoded = properties.maxFileSizeOrDefault() * 2 + 1024 * 1024;
        JsonNode blob = apiGet("/repos/" + repo + "/git/blobs/" + sha, maxEncoded);
        String content = blob.path("content").asText("");
        if (content.isEmpty()) {
            throw new CrawlException("文件内容为空");
        }
        try {
            if ("base64".equalsIgnoreCase(blob.path("encoding").asText("base64"))) {
                return java.util.Base64.getMimeDecoder().decode(content);
            }
            return content.getBytes(StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            throw new CrawlException("文件内容解码失败");
        }
    }

    private Response fetch(String url, long maxBytes, int maxRedirects, boolean validateSafety) throws Exception {
        URI current = URI.create(url);
        for (int i = 0; i <= maxRedirects; i++) {
            if (validateSafety) {
                current = UrlSafety.validatePublicHttpUrl(current.toString(), properties.allowPrivateNetworkOrDefault());
            }
            HttpRequest request = HttpRequest.newBuilder(current)
                    .timeout(Duration.ofMillis(properties.requestTimeoutMsOrDefault()))
                    .header("User-Agent", UA)
                    .header("Accept", "text/markdown, application/pdf, text/plain, */*;q=0.1")
                    .GET()
                    .build();
            Response resp = send(request, maxBytes, current, validateSafety);
            if (resp.status >= 300 && resp.status < 400 && resp.location != null) {
                if (i == maxRedirects) {
                    throw new CrawlException("重定向次数过多");
                }
                URI next = current.resolve(resp.location);
                current = next;
                continue;
            }
            return resp;
        }
        throw new CrawlException("重定向次数过多");
    }

    private Response send(HttpRequest request, long maxBytes, URI current, boolean validateRedirectTarget) throws Exception {
        HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
        byte[] body;
        try (InputStream in = response.body()) {
            body = readLimited(in, maxBytes);
        }
        String location = response.headers().firstValue("Location").orElse(null);
        if (location != null && response.statusCode() >= 300 && response.statusCode() < 400) {
            URI next = current.resolve(location);
            if (validateRedirectTarget) {
                UrlSafety.validatePublicHttpUrl(next.toString(), properties.allowPrivateNetworkOrDefault());
            }
            location = next.toString();
        }
        String contentType = response.headers().firstValue("Content-Type").orElse("");
        return new Response(response.statusCode(), body, contentType, location, current);
    }

    private static byte[] readLimited(InputStream in, long maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        long total = 0;
        int read;
        while ((read = in.read(buffer)) != -1) {
            total += read;
            if (total > maxBytes) {
                throw new IOException("文件超过大小限制");
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    // ---------- 解析辅助 ----------

    private static String withAttribution(String contentMd, String sourceName, String sourceUrl, String license) {
        String body = contentMd;
        if (body.length() > MAX_MARKDOWN_CHARS) {
            body = body.substring(0, MAX_MARKDOWN_CHARS) + "\n\n> （内容过长已截断，完整内容请查看原文链接）";
        }
        String licenseText = license == null || license.isBlank() ? "请遵循原站许可协议" : license;
        String attribution = "\n\n---\n\n> 本资料由系统从开源来源自动同步：" + sourceName + " <" + sourceUrl
                + ">，许可证：" + licenseText + "。如有侵权请联系管理员下架。\n";
        String result = body + attribution;
        return result.length() > MAX_CONTENT_CHARS ? result.substring(0, MAX_CONTENT_CHARS) : result;
    }

    /** 去除 Markdown 开头的 YAML front matter，避免元数据被当作正文展示 */
    static String stripFrontMatter(String markdown) {
        if (markdown == null) {
            return null;
        }
        return FRONT_MATTER_PATTERN.matcher(markdown).replaceFirst("");
    }

    /** 从 YAML front matter 中提取 title 字段（去掉首尾引号），没有则返回 null */
    static String extractFrontMatterTitle(String markdown) {
        if (markdown == null) {
            return null;
        }
        Matcher fm = FRONT_MATTER_PATTERN.matcher(markdown);
        if (!fm.find()) {
            return null;
        }
        Matcher title = FRONT_MATTER_TITLE_PATTERN.matcher(fm.group(1));
        if (!title.find()) {
            return null;
        }
        String value = title.group(1).trim();
        if (value.length() >= 2 && ((value.startsWith("\"") && value.endsWith("\""))
                || (value.startsWith("'") && value.endsWith("'")))) {
            value = value.substring(1, value.length() - 1).trim();
        }
        return value.isEmpty() ? null : value;
    }

    private static String extractTitle(String markdown, String fallback) {
        Matcher matcher = H1_PATTERN.matcher(markdown);
        if (matcher.find()) {
            String heading = matcher.group(1).replaceAll("[#*`>]", "").trim();
            String lower = heading.toLowerCase(Locale.ROOT);
            boolean generic = heading.isEmpty() || heading.startsWith("http://") || heading.startsWith("https://")
                    || Set.of("readme", "index", "home", "booknotes").contains(lower);
            if (!generic) {
                return truncate(heading, 128);
            }
        }
        return truncate(fallback == null || fallback.isBlank() ? "未命名资料" : fallback, 128);
    }

    private static String fallbackTitle(String path) {
        String name = fileName(path);
        if (name == null || name.isBlank()) {
            return "未命名资料";
        }
        String lower = name.toLowerCase(Locale.ROOT);
        if (Set.of("readme", "index", "home", "overview", "summary", "booknotes").contains(lower)) {
            String cleaned = path.replace('\\', '/');
            int last = cleaned.lastIndexOf('/');
            if (last > 0) {
                String parent = cleaned.substring(0, last);
                int prev = parent.lastIndexOf('/');
                String dir = prev >= 0 ? parent.substring(prev + 1) : parent;
                if (!dir.isBlank()) {
                    return dir + " · " + name;
                }
            }
        }
        return name;
    }

    private static boolean approved(ResourceSource source) {
        return source.getAutoApprove() == null || source.getAutoApprove() == 1;
    }

    private static boolean isPdf(byte[] bytes) {
        return bytes != null && bytes.length >= 4 && bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F';
    }

    /**
     * 是否为可用的中文 Markdown 文章：有足够正文长度、汉字占比达标，且不是以链接为主的书单/导航列表。
     */
    static boolean isUsableChineseArticle(String markdown) {
        if (markdown == null) {
            return false;
        }
        String body = markdown.trim();
        if (body.length() < MIN_ARTICLE_CHARS) {
            return false;
        }
        if (!isChineseContent(body)) {
            return false;
        }
        return !isLinkList(body);
    }

    /** 汉字数量达标且汉字在字母类字符中占比不低于阈值 */
    static boolean isChineseContent(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        int cjk = countMatches(CJK_PATTERN, text);
        if (cjk < MIN_CHINESE_CHARS) {
            return false;
        }
        int latin = countMatches(LATIN_PATTERN, text);
        return cjk * 100L >= (cjk + latin) * MIN_CHINESE_RATIO_PERCENT;
    }

    /** 是否以 Markdown 链接列表为主（如 awesome 书单、导航目录） */
    static boolean isLinkList(String markdown) {
        String[] lines = markdown.split("\\R");
        int nonEmpty = 0;
        int linkLines = 0;
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty()) {
                continue;
            }
            nonEmpty++;
            if (MD_LINK_PATTERN.matcher(line).find() || BARE_URL_LINE_PATTERN.matcher(line).matches()) {
                linkLines++;
            }
        }
        return linkLines >= 5 && nonEmpty > 0 && linkLines * 100L >= nonEmpty * 35L;
    }

    /**
     * 是否为可用的中文 PDF：结构合法且可解析、非加密；优先校验文本层是否为中文。
     * 无文本层的扫描版 PDF 退而依据文件名是否含中文判断。
     */
    static boolean isUsableChinesePdf(byte[] bytes, String nameHint) {
        if (!isPdf(bytes)) {
            return false;
        }
        try (PDDocument document = PDDocument.load(bytes)) {
            if (document.isEncrypted() || document.getNumberOfPages() < 1) {
                return false;
            }
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setStartPage(1);
            stripper.setEndPage(Math.min(document.getNumberOfPages(), 8));
            String text = stripper.getText(document);
            if (countMatches(CJK_PATTERN, text) >= 50) {
                return isChineseContent(text);
            }
            String hint = nameHint == null ? "" : nameHint;
            if (hint.contains("%")) {
                try {
                    hint = java.net.URLDecoder.decode(hint, StandardCharsets.UTF_8);
                } catch (Exception ignored) {
                    // 保留原始路径继续判断
                }
            }
            String stem = fileName(hint);
            return CJK_PATTERN.matcher(stem).find();
        } catch (Exception ex) {
            return false;
        }
    }

    private static int countMatches(Pattern pattern, String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        int count = 0;
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            count++;
        }
        return count;
    }

    private static String fileName(String path) {
        if (path == null || path.isBlank()) {
            return "未命名资料";
        }
        int slash = path.lastIndexOf('/');
        String name = slash >= 0 ? path.substring(slash + 1) : path;
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private static String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String encodeSegment(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String encodePath(String path) {
        return java.util.Arrays.stream(path.split("/"))
                .map(ResourceCrawlService::encodeSegment)
                .collect(Collectors.joining("/"));
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static final class Counter {
        int created;
        int skipped;
        int failed;
    }

    private record FileCandidate(String path, String sha, String kind, long size) {
    }

    private record Response(int status, byte[] body, String contentType, String location, URI finalUri) {
    }

    private static class CrawlException extends Exception {
        CrawlException(String message) {
            super(message);
        }
    }
}
