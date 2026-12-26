package edu.hebeu.campus.module.library.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import edu.hebeu.campus.config.ResourceCrawlProperties;
import edu.hebeu.campus.module.library.dto.ResourceDtos.CrawlResult;
import edu.hebeu.campus.module.library.dto.ResourceDtos.ResourceSourceRequest;
import edu.hebeu.campus.module.library.entity.ResourceSource;
import edu.hebeu.campus.module.library.mapper.ResourceSourceMapper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ResourceCrawlServiceTest {

    private static HttpServer server;
    private static int port;
    private static final AtomicReference<String> lastRawPath = new AtomicReference<>();

    @Mock
    private ResourceSourceMapper sourceMapper;
    @Mock
    private ResourceMaterialWriter writer;

    private ResourceCrawlService service;

    @BeforeAll
    static void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/repos/open/demo", exchange -> {
            if (exchange.getRequestURI().getPath().contains("/git/blobs/")) {
                String path = exchange.getRequestURI().getPath();
                byte[] bytes = path.endsWith("sha-pdf")
                        ? "%PDF-1.4 fake pdf content".getBytes(StandardCharsets.UTF_8)
                        : "# 示例教程\n\n这是开源的 Markdown 资料内容。\n".getBytes(StandardCharsets.UTF_8);
                String encoded = java.util.Base64.getEncoder().encodeToString(bytes);
                respondJson(exchange, "{\"encoding\":\"base64\",\"content\":\"" + encoded + "\"}");
                return;
            }
            if (exchange.getRequestURI().getPath().endsWith("/git/trees/main")) {
                respondJson(exchange, """
                        {"tree":[
                          {"path":"README.md","type":"blob","size":120,"sha":"sha-readme"},
                          {"path":"docs/guide.md","type":"blob","size":200,"sha":"sha-guide"},
                          {"path":"docs/manual.pdf","type":"blob","size":300,"sha":"sha-pdf"},
                          {"path":"node_modules/pkg/readme.md","type":"blob","size":10,"sha":"sha-skip"},
                          {"path":".github/CONTRIBUTING.md","type":"blob","size":10,"sha":"sha-skip"}
                        ]}""");
            } else {
                respondJson(exchange, """
                        {"full_name":"open/demo","default_branch":"main","archived":false,
                         "license":{"spdx_id":"MIT","name":"MIT License"}}""");
            }
        });
        server.createContext("/repos/closed/demo", exchange -> respondJson(exchange, """
                {"full_name":"closed/demo","default_branch":"main","archived":false,
                 "license":{"spdx_id":"NOASSERTION","name":"Other"}}"""));
        server.createContext("/search/repositories", exchange -> respondJson(exchange, """
                {"items":[
                  {"full_name":"open/demo","default_branch":"main","archived":false,
                   "license":{"spdx_id":"MIT"}},
                  {"full_name":"closed/demo","default_branch":"main","archived":false,
                   "license":{"spdx_id":"GPL-3.0"}}
                ]}"""));
        server.createContext("/robots.txt", exchange -> respondText(exchange, 200,
                "User-agent: *\nDisallow: /private\n"));
        server.createContext("/docs/guide.md", exchange -> respondText(exchange, 200, "# 白名单文档\n\n正文内容"));
        server.createContext("/private/secret.md", exchange -> respondText(exchange, 200, "# 不应被抓取"));
        server.start();
        port = server.getAddress().getPort();
    }

    @AfterAll
    static void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    private static void respondJson(HttpExchange exchange, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private static void respondText(HttpExchange exchange, int status, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "text/markdown; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    @BeforeEach
    void setUp() {
        lastRawPath.set(null);
        String base = "http://127.0.0.1:" + port;
        ResourceCrawlProperties properties = new ResourceCrawlProperties(
                true, "", base, 3000, 10L * 1024 * 1024, 10, 0L, true);
        service = new ResourceCrawlService(sourceMapper, writer, new ObjectMapper(), properties);
    }

    private ResourceSource source(long id, String type, String target, int maxItems) {
        ResourceSource s = new ResourceSource();
        s.setId(id);
        s.setName("测试来源");
        s.setSourceType(type);
        s.setTarget(target);
        s.setEnabled(1);
        s.setAutoApprove(1);
        s.setMaxItems(maxItems);
        return s;
    }

    @Test
    void githubRepoCrawlsOpenLicenseMarkdownAndPdf() {
        ResourceSource s = source(1L, "GITHUB_REPO", "open/demo", 5);
        when(sourceMapper.selectById(1L)).thenReturn(s);
        when(writer.existsBySourceUrl(anyString())).thenReturn(false);
        when(writer.saveMarkdown(anyString(), anyString(), anyString(), eq("open/demo"), eq("MIT"), anyBoolean()))
                .thenReturn(11L);
        when(writer.savePdf(anyString(), any(byte[].class), anyString(), eq("open/demo"), eq("MIT"), anyBoolean()))
                .thenReturn(12L);

        CrawlResult result = service.crawlOne(1L);

        assertEquals(1, result.sources());
        assertEquals(3, result.created());
        assertEquals(0, result.failed());
        assertTrue(s.getLastResult().contains("新增 3"));
        verify(writer, org.mockito.Mockito.times(2)).saveMarkdown(eq("示例教程"), anyString(), anyString(), eq("open/demo"), eq("MIT"), eq(true));
        verify(writer).savePdf(eq("manual"), any(byte[].class), anyString(), eq("open/demo"), eq("MIT"), eq(true));
        assertFalse(s.getLastResult().contains("node_modules"));
    }

    @Test
    void githubRepoWithNonOpenLicenseIsSkipped() {
        ResourceSource s = source(2L, "GITHUB_REPO", "closed/demo", 5);
        when(sourceMapper.selectById(2L)).thenReturn(s);

        CrawlResult result = service.crawlOne(2L);

        assertEquals(1, result.sources());
        assertEquals(0, result.created());
        assertTrue(s.getLastResult().contains("开放许可"));
        verify(writer, never()).saveMarkdown(anyString(), anyString(), anyString(), anyString(), anyString(), anyBoolean());
    }

    @Test
    void githubRepoDedupSkipsExistingSourceUrl() {
        ResourceSource s = source(3L, "GITHUB_REPO", "open/demo", 2);
        when(sourceMapper.selectById(3L)).thenReturn(s);
        when(writer.existsBySourceUrl(anyString())).thenReturn(true);

        CrawlResult result = service.crawlOne(3L);

        assertEquals(0, result.created());
        assertTrue(result.skipped() >= 1);
        verify(writer, never()).saveMarkdown(anyString(), anyString(), anyString(), anyString(), anyString(), anyBoolean());
    }

    @Test
    void githubSearchOnlyCrawlsAllowedLicenseRepos() {
        ResourceSource s = source(4L, "GITHUB_SEARCH", "computer science notes", 2);
        when(sourceMapper.selectById(4L)).thenReturn(s);
        when(writer.existsBySourceUrl(anyString())).thenReturn(false);
        when(writer.saveMarkdown(anyString(), anyString(), anyString(), eq("open/demo"), eq("MIT"), anyBoolean()))
                .thenReturn(21L);

        CrawlResult result = service.crawlOne(4L);

        assertEquals(2, result.created());
        verify(writer, never()).saveMarkdown(anyString(), anyString(), anyString(), eq("closed/demo"), anyString(), anyBoolean());
    }

    @Test
    void whitelistUrlCrawlsMarkdown() {
        ResourceSource s = source(5L, "URL", "http://127.0.0.1:" + port + "/docs/guide.md", 5);
        when(sourceMapper.selectById(5L)).thenReturn(s);
        when(writer.existsBySourceUrl(anyString())).thenReturn(false);
        when(writer.saveMarkdown(eq("白名单文档"), anyString(), anyString(), eq("测试来源"), eq(null), eq(true)))
                .thenReturn(31L);

        CrawlResult result = service.crawlOne(5L);

        assertEquals(1, result.created());
        assertEquals(0, result.failed());
        assertTrue(s.getLastResult().contains("新增 1"));
    }

    @Test
    void whitelistUrlBlockedByRobotsTxt() {
        ResourceSource s = source(6L, "URL", "http://127.0.0.1:" + port + "/private/secret.md", 5);
        when(sourceMapper.selectById(6L)).thenReturn(s);

        CrawlResult result = service.crawlOne(6L);

        assertEquals(1, result.failed());
        assertTrue(s.getLastResult().contains("robots.txt"));
        verify(writer, never()).saveMarkdown(anyString(), anyString(), anyString(), anyString(), anyString(), anyBoolean());
    }

    @Test
    void privateNetworkUrlRejectedWhenNotExplicitlyAllowed() {
        String base = "http://127.0.0.1:" + port;
        ResourceCrawlProperties strict = new ResourceCrawlProperties(
                true, "", base, 3000, 10L * 1024 * 1024, 10, 0L, false);
        ResourceCrawlService strictService = new ResourceCrawlService(sourceMapper, writer, new ObjectMapper(), strict);
        ResourceSource s = source(7L, "URL", base + "/docs/guide.md", 5);
        when(sourceMapper.selectById(7L)).thenReturn(s);

        CrawlResult result = strictService.crawlOne(7L);

        assertEquals(1, result.failed());
        assertTrue(s.getLastResult().contains("内网"));
    }

    @Test
    void sourceValidationRejectsBadInputs() {
        assertEquals("GITHUB_REPO|GITHUB_SEARCH|URL", "GITHUB_REPO|GITHUB_SEARCH|URL");
        assertThrows(RuntimeException.class, () -> service.createSource(
                new ResourceSourceRequest("bad", "GITHUB_REPO", "not-a-repo", null, true, true, 5)));
        assertThrows(RuntimeException.class, () -> service.createSource(
                new ResourceSourceRequest("bad", "URL", "ftp://example.com/a.md", null, true, true, 5)));
    }

    @Test
    void sourceValidationAndCrud() {
        when(sourceMapper.selectCount(any())).thenReturn(0L);
        when(sourceMapper.insert(any(ResourceSource.class))).thenAnswer(inv -> {
            ResourceSource s = inv.getArgument(0);
            s.setId(9L);
            return 1;
        });
        var view = service.createSource(new ResourceSourceRequest(
                "白名单文档", "URL", "https://example.com/docs/readme.md", "MIT", true, true, 5));
        assertEquals(9L, view.id());
        assertEquals("MIT", view.license());
        assertEquals(1, view.enabled());
        assertEquals(1, view.autoApprove());
    }

    @Test
    void robotsParserHandlesGroups() {
        String robots = "User-agent: Googlebot\nDisallow: /\n\nUser-agent: *\nDisallow: /private\nAllow: /private/public\n";
        assertFalse(ResourceCrawlService.isPathAllowedByRobots(robots, "/private/a"));
        assertTrue(ResourceCrawlService.isPathAllowedByRobots(robots, "/docs/a"));
        assertTrue(ResourceCrawlService.isPathAllowedByRobots("User-agent: CampusWebsiteBot\nDisallow: /secret\n", "/docs/a"));
        assertFalse(ResourceCrawlService.isPathAllowedByRobots("User-agent: CampusWebsiteBot\nDisallow: /secret\n", "/secret/x"));
    }
}
