package edu.hebeu.campus.module.library.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.api.PageResult;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.library.dto.ExtrasDtos.NoticeRequest;
import edu.hebeu.campus.module.library.dto.ExtrasDtos.NoticeSourceRequest;
import edu.hebeu.campus.module.library.entity.Notice;
import edu.hebeu.campus.module.library.entity.NoticeSource;
import edu.hebeu.campus.module.library.mapper.NoticeMapper;
import edu.hebeu.campus.module.library.mapper.NoticeSourceMapper;
import edu.hebeu.campus.support.TableInfoTestSupport;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NoticeServiceTest {

    private static HttpServer server;
    private static int port;

    private final NoticeMapper noticeMapper = mock(NoticeMapper.class);
    private final NoticeSourceMapper sourceMapper = mock(NoticeSourceMapper.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private NoticeService service;

    @BeforeAll
    static void startServer() throws Exception {
        TableInfoTestSupport.init(Notice.class, NoticeSource.class);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/list.htm", exchange -> respond(exchange, """
                <html><body>
                  <a href="/info/1001.htm">关于2027年寒假放假安排的通知</a>
                  <a href="/info/1002.htm">短</a>
                  <a href="/other/abc.htm">不匹配规则的通知链接文本</a>
                </body></html>
                """));
        server.createContext("/info/1001.htm", exchange -> respond(exchange, """
                <html><head><title>备用标题</title></head><body>
                  <h1>关于2027年寒假放假安排的通知</h1>
                  <span class="date">发布日期：2026-12-20</span>
                  <div class="v_news_content">
                    <p>请各位同学按照学校通知安排寒假放假时间。</p>
                    <script>alert('xss')</script>
                    <a href="/files/plan.pdf">附件一.pdf</a>
                  </div>
                </body></html>
                """));
        server.start();
        port = server.getAddress().getPort();
    }

    @AfterAll
    static void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    private static void respond(com.sun.net.httpserver.HttpExchange exchange, String html) throws IOException {
        byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "text/html; charset=UTF-8");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    @BeforeEach
    void setUp() {
        service = new NoticeService(noticeMapper, sourceMapper, objectMapper, true);
    }

    private Notice notice(Long id, String status) {
        Notice n = new Notice();
        n.setId(id);
        n.setTitle("通知");
        n.setCategory("JWC");
        n.setStatus(status);
        return n;
    }

    private NoticeSource source(Long id, String url, int enabled) {
        NoticeSource s = new NoticeSource();
        s.setId(id);
        s.setName("测试来源");
        s.setCategory("JWC");
        s.setListUrl(url);
        s.setEnabled(enabled);
        return s;
    }

    // ---------- 通知 CRUD / 状态 ----------

    @Test
    void manualCreateSanitizesHtmlAndPublishes() {
        String dirty = "<p onclick=\"alert(1)\">正文</p><script>alert('x')</script><a href=\"javascript:alert(1)\">链接</a>"
                + "<table><tr><td>单元格</td></tr></table>";
        NoticeRequest request = new NoticeRequest("  关于考试安排的通知  ", "JWC", null, dirty, "[{\"name\":\"a.pdf\"}]");

        Notice created = service.manualCreate(request, 8L);

        assertEquals("关于考试安排的通知", created.getTitle());
        assertEquals(NoticeService.ORIGIN_MANUAL, created.getOrigin());
        assertEquals(NoticeService.STATUS_PUBLISHED, created.getStatus());
        assertEquals(8L, created.getReviewerId());
        assertEquals(LocalDate.now(), created.getPublishTime());
        assertFalse(created.getContentHtml().contains("<script"));
        assertFalse(created.getContentHtml().contains("onclick"));
        assertFalse(created.getContentHtml().contains("javascript:"));
        assertTrue(created.getContentHtml().contains("<table"));
        assertTrue(created.getContentHtml().contains("正文"));
        verify(noticeMapper).insert(created);
    }

    @Test
    void updateMissingNoticeNotFoundAndUpdateAppliesRequest() {
        when(noticeMapper.selectById(404L)).thenReturn(null);
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.update(404L, new NoticeRequest("t", "JWC", null, null, null))).getErrorCode());

        Notice existing = notice(1L, NoticeService.STATUS_PUBLISHED);
        when(noticeMapper.selectById(1L)).thenReturn(existing);
        Notice updated = service.update(1L, new NoticeRequest(" 新标题 ", "SCHOOL", LocalDate.of(2027, 1, 1), "<p>内容</p>", null));
        assertEquals("新标题", updated.getTitle());
        assertEquals("SCHOOL", updated.getCategory());
        assertEquals(LocalDate.of(2027, 1, 1), updated.getPublishTime());
        assertEquals("<p>内容</p>", updated.getContentHtml());
        verify(noticeMapper).updateById(existing);
    }

    @Test
    void approveOnlyPendingAndOtherTransitions() {
        Notice pending = notice(1L, NoticeService.STATUS_PENDING);
        when(noticeMapper.selectById(1L)).thenReturn(pending);
        assertEquals(NoticeService.STATUS_PUBLISHED, service.approve(1L, 8L).getStatus());
        assertEquals(8L, pending.getReviewerId());
        assertEquals(ErrorCode.ILLEGAL_STATE, assertThrows(BusinessException.class,
                () -> service.approve(1L, 8L)).getErrorCode());

        when(noticeMapper.selectById(2L)).thenReturn(notice(2L, NoticeService.STATUS_PENDING));
        assertEquals(NoticeService.STATUS_IGNORED, service.ignore(2L, 8L).getStatus());
        when(noticeMapper.selectById(3L)).thenReturn(notice(3L, NoticeService.STATUS_PUBLISHED));
        assertEquals(NoticeService.STATUS_HIDDEN, service.hide(3L, 8L).getStatus());

        service.delete(3L);
        verify(noticeMapper).deleteById(3L);
        when(noticeMapper.selectById(99L)).thenReturn(null);
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class, () -> service.delete(99L)).getErrorCode());
    }

    @Test
    void detailPublicOnlyReturnsPublished() {
        when(noticeMapper.selectById(1L)).thenReturn(notice(1L, NoticeService.STATUS_PUBLISHED));
        assertEquals(1L, service.detailPublic(1L).getId());
        when(noticeMapper.selectById(2L)).thenReturn(notice(2L, NoticeService.STATUS_PENDING));
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class, () -> service.detailPublic(2L)).getErrorCode());
        when(noticeMapper.selectById(3L)).thenReturn(null);
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class, () -> service.detailPublic(3L)).getErrorCode());
    }

    @Test
    void listQueriesBuildPageResult() {
        Page<Notice> page = new Page<>(1, 10);
        page.setRecords(List.of(notice(1L, NoticeService.STATUS_PUBLISHED)));
        page.setTotal(1);
        doReturn(page).when(noticeMapper).selectPage(any(), any());

        PageResult<Notice> publicResult = service.listPublic("JWC", 1, 10);
        assertEquals(1L, publicResult.total());
        service.listPublic(null, 0, 999);

        PageResult<Notice> adminResult = service.listForAdmin("PENDING", "JWC", "考试", 1, 10);
        assertEquals(1L, adminResult.total());
        service.listForAdmin(null, null, null, 1, 10);
    }

    // ---------- 来源管理 ----------

    @Test
    void sourceCrudAndDuplicateRejected() {
        NoticeSourceRequest request = new NoticeSourceRequest("  教务处  ", "JWC", "  https://example.edu.cn/list.htm  ", null);
        when(sourceMapper.selectCount(any())).thenReturn(0L);
        NoticeSource created = service.createSource(request);
        assertEquals("教务处", created.getName());
        assertEquals("https://example.edu.cn/list.htm", created.getListUrl());
        assertEquals(1, created.getEnabled());
        verify(sourceMapper).insert(created);

        when(sourceMapper.selectCount(any())).thenReturn(1L);
        assertEquals(ErrorCode.CONFLICT, assertThrows(BusinessException.class,
                () -> service.createSource(request)).getErrorCode());

        when(sourceMapper.selectById(1L)).thenReturn(created);
        NoticeSource updated = service.updateSource(1L, new NoticeSourceRequest("新名称", "SCHOOL", "https://a.com", false));
        assertEquals("新名称", updated.getName());
        assertEquals(0, updated.getEnabled());
        service.updateSource(1L, new NoticeSourceRequest("新名称", "SCHOOL", "https://a.com", null));
        assertEquals(0, updated.getEnabled());

        when(sourceMapper.selectById(404L)).thenReturn(null);
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.updateSource(404L, request)).getErrorCode());
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class, () -> service.deleteSource(404L)).getErrorCode());

        service.deleteSource(1L);
        verify(sourceMapper).deleteById(1L);
        when(sourceMapper.selectList(any())).thenReturn(List.of(created));
        assertEquals(1, service.listSources().size());
    }

    // ---------- 爬取 ----------

    @Test
    void crawlNowParsesListAndDetailSanitizesAndDeduplicatesWithinRun() {
        String listUrl = "http://127.0.0.1:" + port + "/list.htm";
        NoticeSource source = source(5L, listUrl, 1);
        when(sourceMapper.selectList(any())).thenReturn(List.of(source));
        when(noticeMapper.selectCount(any())).thenReturn(0L);

        int inserted = service.crawlNow();

        assertEquals(1, inserted);
        ArgumentCaptor<Notice> captor = ArgumentCaptor.forClass(Notice.class);
        verify(noticeMapper).insert(captor.capture());
        Notice created = captor.getValue();
        assertEquals("关于2027年寒假放假安排的通知", created.getTitle());
        assertEquals(LocalDate.of(2026, 12, 20), created.getPublishTime());
        assertEquals(5L, created.getSourceId());
        assertEquals("JWC", created.getCategory());
        assertEquals(NoticeService.ORIGIN_CRAWLED, created.getOrigin());
        assertEquals(NoticeService.STATUS_PENDING, created.getStatus());
        assertEquals("http://127.0.0.1:" + port + "/info/1001.htm", created.getOriginalUrl());
        assertTrue(created.getContentHtml().contains("请各位同学按照学校通知安排寒假放假时间"));
        assertFalse(created.getContentHtml().contains("script"));
        assertFalse(created.getContentHtml().contains("alert"));
        assertNotNull(created.getAttachments());
        assertTrue(created.getAttachments().contains("附件一.pdf"));
        assertTrue(created.getAttachments().contains("plan.pdf"));
        assertNotNull(source.getLastCrawlAt());
        verify(sourceMapper).updateById(source);
    }

    @Test
    void crawlSkipsExistingUrlsAndContinuesWhenOneSourceFails() {
        String listUrl = "http://127.0.0.1:" + port + "/list.htm";
        NoticeSource good = source(5L, listUrl, 1);
        NoticeSource bad = source(6L, "http://127.0.0.1:1/list.htm", 1);
        when(sourceMapper.selectList(any())).thenReturn(List.of(bad, good));
        when(noticeMapper.selectCount(any())).thenReturn(1L);

        int inserted = service.crawlNow();

        assertEquals(0, inserted);
        verify(noticeMapper, never()).insert(any(Notice.class));
        verify(sourceMapper).updateById(good);
        verify(sourceMapper, never()).updateById(bad);
    }

    @Test
    void crawlAutoApprovesWhenSourceConfigRequestsIt() {
        String listUrl = "http://127.0.0.1:" + port + "/list.htm";
        NoticeSource source = source(5L, listUrl, 1);
        source.setCrawlConfig("{\"autoApprove\":true}");
        when(sourceMapper.selectList(any())).thenReturn(List.of(source));
        when(noticeMapper.selectCount(any())).thenReturn(0L);

        int inserted = service.crawlNow();

        assertEquals(1, inserted);
        ArgumentCaptor<Notice> captor = ArgumentCaptor.forClass(Notice.class);
        verify(noticeMapper).insert(captor.capture());
        assertEquals(NoticeService.STATUS_PUBLISHED, captor.getValue().getStatus());
    }

    @Test
    void crawlInvalidSourceConfigFallsBackToPending() {
        String listUrl = "http://127.0.0.1:" + port + "/list.htm";
        NoticeSource source = source(5L, listUrl, 1);
        source.setCrawlConfig("not-json");
        when(sourceMapper.selectList(any())).thenReturn(List.of(source));
        when(noticeMapper.selectCount(any())).thenReturn(0L);

        assertEquals(1, service.crawlNow());
        ArgumentCaptor<Notice> captor = ArgumentCaptor.forClass(Notice.class);
        verify(noticeMapper).insert(captor.capture());
        assertEquals(NoticeService.STATUS_PENDING, captor.getValue().getStatus());
    }

    @Test
    void scheduledCrawlRespectsSwitchAndSwallowsErrors() {
        NoticeService disabled = new NoticeService(noticeMapper, sourceMapper, objectMapper, false);
        disabled.scheduledCrawl();
        verify(sourceMapper, never()).selectList(any());

        when(sourceMapper.selectList(any())).thenThrow(new RuntimeException("db down"));
        service.scheduledCrawl();
    }
}
