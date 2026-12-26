package edu.hebeu.campus.module.library.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.api.PageResult;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.library.dto.ExtrasDtos.NoticeRequest;
import edu.hebeu.campus.module.library.dto.ExtrasDtos.NoticeSourceRequest;
import edu.hebeu.campus.module.library.entity.Notice;
import edu.hebeu.campus.module.library.entity.NoticeSource;
import edu.hebeu.campus.module.library.mapper.NoticeMapper;
import edu.hebeu.campus.module.library.mapper.NoticeSourceMapper;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Safelist;
import org.jsoup.select.Elements;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 通知公告：公开列表、手动发布、审核（爬取内容待审核）、爬取来源管理、Jsoup 定时爬取。
 */
@Service
public class NoticeService {

    private static final Logger log = LoggerFactory.getLogger(NoticeService.class);
    private static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 CampusWebsiteBot/1.0";
    private static final Pattern DATE_PATTERN = Pattern.compile("(20\\d{2})\\s*[-/.年]\\s*(\\d{1,2})\\s*[-/.月]\\s*(\\d{1,2})");
    private static final Pattern ATTACH_PATTERN = Pattern.compile("(?i).*\\.(pdf|docx?|xlsx?|pptx?|zip|rar|7z)(\\?.*)?$");

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_PUBLISHED = "PUBLISHED";
    public static final String STATUS_HIDDEN = "HIDDEN";
    public static final String STATUS_IGNORED = "IGNORED";
    public static final String ORIGIN_CRAWLED = "CRAWLED";
    public static final String ORIGIN_MANUAL = "MANUAL";

    private final NoticeMapper noticeMapper;
    private final NoticeSourceMapper sourceMapper;
    private final ObjectMapper objectMapper;
    private final boolean crawlEnabled;

    public NoticeService(NoticeMapper noticeMapper, NoticeSourceMapper sourceMapper, ObjectMapper objectMapper,
                         @Value("${campus.crawl.enabled:true}") boolean crawlEnabled) {
        this.noticeMapper = noticeMapper;
        this.sourceMapper = sourceMapper;
        this.objectMapper = objectMapper;
        this.crawlEnabled = crawlEnabled;
    }

    // ---------- 公开 ----------

    public PageResult<Notice> listPublic(String category, long page, long size) {
        Page<Notice> pageParam = new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 50));
        LambdaQueryWrapper<Notice> query = Wrappers.<Notice>lambdaQuery()
                .select(Notice::getId, Notice::getSourceId, Notice::getCategory, Notice::getTitle, Notice::getPublishTime,
                        Notice::getOriginalUrl, Notice::getAttachments, Notice::getOrigin, Notice::getStatus, Notice::getCreatedAt)
                .eq(Notice::getStatus, STATUS_PUBLISHED);
        if (category != null && !category.isBlank()) {
            query.eq(Notice::getCategory, category);
        }
        query.orderByDesc(Notice::getPublishTime, Notice::getId);
        IPage<Notice> result = noticeMapper.selectPage(pageParam, query);
        return PageResult.of(result);
    }

    public Notice detailPublic(Long id) {
        Notice notice = noticeMapper.selectById(id);
        if (notice == null || !STATUS_PUBLISHED.equals(notice.getStatus())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "通知不存在或未发布");
        }
        return notice;
    }

    // ---------- 管理端 ----------

    public PageResult<Notice> listForAdmin(String status, String category, String keyword, long page, long size) {
        Page<Notice> pageParam = new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 50));
        LambdaQueryWrapper<Notice> query = Wrappers.<Notice>lambdaQuery()
                .select(Notice::getId, Notice::getSourceId, Notice::getCategory, Notice::getTitle, Notice::getPublishTime,
                        Notice::getOriginalUrl, Notice::getAttachments, Notice::getOrigin, Notice::getStatus,
                        Notice::getReviewerId, Notice::getCreatedAt)
                .orderByDesc(Notice::getCreatedAt, Notice::getId);
        if (status != null && !status.isBlank()) {
            query.eq(Notice::getStatus, status);
        }
        if (category != null && !category.isBlank()) {
            query.eq(Notice::getCategory, category);
        }
        if (keyword != null && !keyword.isBlank()) {
            query.like(Notice::getTitle, keyword.trim());
        }
        return PageResult.of(noticeMapper.selectPage(pageParam, query));
    }

    public Notice manualCreate(NoticeRequest request, Long reviewerId) {
        Notice notice = new Notice();
        applyRequest(notice, request);
        notice.setOrigin(ORIGIN_MANUAL);
        notice.setStatus(STATUS_PUBLISHED);
        notice.setReviewerId(reviewerId);
        noticeMapper.insert(notice);
        return notice;
    }

    public Notice update(Long id, NoticeRequest request) {
        Notice notice = require(id);
        applyRequest(notice, request);
        noticeMapper.updateById(notice);
        return notice;
    }

    public Notice approve(Long id, Long reviewerId) {
        Notice notice = require(id);
        if (!STATUS_PENDING.equals(notice.getStatus())) {
            throw new BusinessException(ErrorCode.ILLEGAL_STATE, "仅待审核的通知可以通过");
        }
        notice.setStatus(STATUS_PUBLISHED);
        notice.setReviewerId(reviewerId);
        noticeMapper.updateById(notice);
        return notice;
    }

    public Notice ignore(Long id, Long reviewerId) {
        Notice notice = require(id);
        notice.setStatus(STATUS_IGNORED);
        notice.setReviewerId(reviewerId);
        noticeMapper.updateById(notice);
        return notice;
    }

    public Notice hide(Long id, Long reviewerId) {
        Notice notice = require(id);
        notice.setStatus(STATUS_HIDDEN);
        notice.setReviewerId(reviewerId);
        noticeMapper.updateById(notice);
        return notice;
    }

    public void delete(Long id) {
        require(id);
        noticeMapper.deleteById(id);
    }

    // ---------- 来源管理 ----------

    public List<NoticeSource> listSources() {
        return sourceMapper.selectList(Wrappers.<NoticeSource>lambdaQuery().orderByAsc(NoticeSource::getId));
    }

    public NoticeSource createSource(NoticeSourceRequest request) {
        if (sourceMapper.selectCount(Wrappers.<NoticeSource>lambdaQuery().eq(NoticeSource::getListUrl, request.listUrl().trim())) > 0) {
            throw new BusinessException(ErrorCode.CONFLICT, "该列表页地址已存在");
        }
        NoticeSource source = new NoticeSource();
        source.setName(request.name().trim());
        source.setCategory(request.category());
        source.setListUrl(request.listUrl().trim());
        source.setEnabled(Boolean.FALSE.equals(request.enabled()) ? 0 : 1);
        sourceMapper.insert(source);
        return source;
    }

    public NoticeSource updateSource(Long id, NoticeSourceRequest request) {
        NoticeSource source = requireSource(id);
        source.setName(request.name().trim());
        source.setCategory(request.category());
        source.setListUrl(request.listUrl().trim());
        if (request.enabled() != null) {
            source.setEnabled(request.enabled() ? 1 : 0);
        }
        sourceMapper.updateById(source);
        return source;
    }

    public void deleteSource(Long id) {
        requireSource(id);
        sourceMapper.deleteById(id);
    }

    // ---------- 爬取 ----------

    @Scheduled(fixedDelayString = "${campus.crawl.interval-ms:1800000}", initialDelayString = "${campus.crawl.initial-delay-ms:120000}")
    public void scheduledCrawl() {
        if (!crawlEnabled) {
            return;
        }
        try {
            int count = crawlNow();
            if (count > 0) {
                log.info("定时爬取完成，新增待审核通知 {} 条", count);
            }
        } catch (Exception ex) {
            log.warn("定时爬取通知失败: {}", ex.getMessage());
        }
    }

    /**
     * 立即爬取所有启用的来源，返回本次新增的待审核通知数量。单个来源失败不影响其他来源。
     */
    public int crawlNow() {
        int total = 0;
        List<NoticeSource> sources = sourceMapper.selectList(Wrappers.<NoticeSource>lambdaQuery().eq(NoticeSource::getEnabled, 1));
        for (NoticeSource source : sources) {
            try {
                total += crawlSource(source);
                source.setLastCrawlAt(LocalDateTime.now());
                sourceMapper.updateById(source);
            } catch (Exception ex) {
                log.warn("爬取来源「{}」失败: {}", source.getName(), ex.getMessage());
            }
        }
        return total;
    }

    private int crawlSource(NoticeSource source) throws Exception {
        Document listDoc = Jsoup.connect(source.getListUrl()).userAgent(UA).timeout(10000).get();
        Map<String, String> candidates = new LinkedHashMap<>();
        for (Element a : listDoc.select("a[href]")) {
            String href = a.absUrl("href");
            String text = a.text().trim();
            if (href.isBlank() || text.length() < 8 || text.length() > 120) {
                continue;
            }
            if (!(href.contains("/info/") || href.matches(".*\\d{2,}.*\\.(htm|html|shtml)(\\?.*)?$"))) {
                continue;
            }
            candidates.putIfAbsent(href, text);
            if (candidates.size() >= 15) {
                break;
            }
        }
        int inserted = 0;
        boolean autoApprove = autoApprove(source);
        for (Map.Entry<String, String> entry : candidates.entrySet()) {
            String url = entry.getKey();
            if (noticeMapper.selectCount(Wrappers.<Notice>lambdaQuery().eq(Notice::getOriginalUrl, url)) > 0) {
                continue;
            }
            try {
                Thread.sleep(400);
                Document detail = Jsoup.connect(url).userAgent(UA).timeout(10000).get();
                Notice notice = new Notice();
                notice.setSourceId(source.getId());
                notice.setCategory(source.getCategory());
                notice.setTitle(extractTitle(detail, entry.getValue()));
                notice.setPublishTime(extractDate(detail));
                notice.setOriginalUrl(url);
                notice.setContentHtml(extractContent(detail));
                notice.setAttachments(extractAttachments(detail));
                notice.setOrigin(ORIGIN_CRAWLED);
                notice.setStatus(autoApprove ? STATUS_PUBLISHED : STATUS_PENDING);
                noticeMapper.insert(notice);
                inserted++;
            } catch (Exception ex) {
                log.debug("解析通知详情失败 {}: {}", url, ex.getMessage());
            }
        }
        return inserted;
    }

    /** 来源 crawl_config 中配置 {"autoApprove":true} 时，爬取结果直接发布（如教务处官方通知/快讯，供首页展示） */
    private boolean autoApprove(NoticeSource source) {
        String config = source.getCrawlConfig();
        if (config == null || config.isBlank()) {
            return false;
        }
        try {
            return objectMapper.readTree(config).path("autoApprove").asBoolean(false);
        } catch (Exception ex) {
            return false;
        }
    }

    private String extractTitle(Document detail, String fallback) {
        for (String selector : List.of("h1", ".article-title", ".title", ".v_news_title", ".arti_title")) {
            Element el = detail.selectFirst(selector);
            if (el != null && !el.text().isBlank()) {
                return limit(el.text().trim(), 250);
            }
        }
        String docTitle = detail.title();
        if (docTitle != null && !docTitle.isBlank()) {
            return limit(docTitle.trim(), 250);
        }
        return limit(fallback, 250);
    }

    private LocalDate extractDate(Document detail) {
        String candidate = "";
        for (String selector : List.of(".date", ".time", ".publish", ".info", ".fbrq", ".arti_metas", ".v_news_date")) {
            Element el = detail.selectFirst(selector);
            if (el != null && !el.text().isBlank()) {
                candidate = el.text();
                break;
            }
        }
        if (candidate.isBlank()) {
            candidate = detail.text();
        }
        Matcher matcher = DATE_PATTERN.matcher(candidate);
        if (matcher.find()) {
            try {
                return LocalDate.of(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)), Integer.parseInt(matcher.group(3)));
            } catch (Exception ignored) {
                return null;
            }
        }
        return null;
    }

    private String extractContent(Document detail) {
        for (String selector : List.of(".v_news_content", "#vsb_content", ".article-content", ".TRS_Editor", ".content", "article")) {
            Element el = detail.selectFirst(selector);
            if (el != null && el.text().trim().length() > 10) {
                return Jsoup.clean(el.html(), "https://hebeu.edu.cn/", contentSafelist());
            }
        }
        return "";
    }

    private String extractAttachments(Document detail) {
        List<Map<String, String>> list = new ArrayList<>();
        for (Element a : detail.select("a[href]")) {
            String href = a.absUrl("href");
            if (ATTACH_PATTERN.matcher(href).matches() && list.size() < 10) {
                Map<String, String> item = new LinkedHashMap<>();
                String name = a.text().trim();
                item.put("name", name.isEmpty() ? "附件" : limit(name, 120));
                item.put("url", href);
                list.add(item);
            }
        }
        if (list.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(list);
        } catch (Exception ex) {
            return null;
        }
    }

    private Safelist contentSafelist() {
        return Safelist.relaxed()
                .addTags("table", "thead", "tbody", "tr", "td", "th", "span", "div", "hr")
                .addAttributes(":all", "style", "colspan", "rowspan")
                .addAttributes("a", "target")
                .addProtocols("a", "href", "http", "https", "mailto");
    }

    private void applyRequest(Notice notice, NoticeRequest request) {
        notice.setTitle(request.title().trim());
        notice.setCategory(request.category());
        notice.setPublishTime(request.publishTime() == null ? LocalDate.now() : request.publishTime());
        String html = request.contentHtml() == null ? "" : Jsoup.clean(request.contentHtml(), "https://hebeu.edu.cn/", contentSafelist());
        notice.setContentHtml(html);
        notice.setAttachments(request.attachments());
    }

    private Notice require(Long id) {
        Notice notice = noticeMapper.selectById(id);
        if (notice == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "通知不存在");
        }
        return notice;
    }

    private NoticeSource requireSource(Long id) {
        NoticeSource source = sourceMapper.selectById(id);
        if (source == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "来源不存在");
        }
        return source;
    }

    private String limit(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
