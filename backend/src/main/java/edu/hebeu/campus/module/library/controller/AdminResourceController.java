package edu.hebeu.campus.module.library.controller;

import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.library.dto.ResourceDtos.CrawlResult;
import edu.hebeu.campus.module.library.dto.ResourceDtos.PaidResourceRequest;
import edu.hebeu.campus.module.library.dto.ResourceDtos.PaidResourceView;
import edu.hebeu.campus.module.library.dto.ResourceDtos.ResourceSourceRequest;
import edu.hebeu.campus.module.library.dto.ResourceDtos.ResourceSourceView;
import edu.hebeu.campus.module.library.service.PaidResourceService;
import edu.hebeu.campus.module.library.service.ResourceCrawlService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "管理-开源抓取与正版资源")
@RestController
@RequestMapping("/api/v1/admin")
public class AdminResourceController {

    private final ResourceCrawlService crawlService;
    private final PaidResourceService paidResourceService;

    public AdminResourceController(ResourceCrawlService crawlService, PaidResourceService paidResourceService) {
        this.crawlService = crawlService;
        this.paidResourceService = paidResourceService;
    }

    // ---------- 开源资料抓取来源 ----------

    @PreAuthorize("hasAuthority('resource-source:manage')")
    @Operation(summary = "抓取来源列表")
    @GetMapping("/resource-sources")
    public Result<List<ResourceSourceView>> sources() {
        return Result.ok(crawlService.listSources());
    }

    @PreAuthorize("hasAuthority('resource-source:manage')")
    @Operation(summary = "新增抓取来源（GitHub 仓库 / GitHub 搜索 / Markdown·PDF 直链白名单）")
    @PostMapping("/resource-sources")
    public Result<ResourceSourceView> createSource(@Valid @RequestBody ResourceSourceRequest request) {
        return Result.ok(crawlService.createSource(request));
    }

    @PreAuthorize("hasAuthority('resource-source:manage')")
    @Operation(summary = "修改抓取来源")
    @PutMapping("/resource-sources/{id}")
    public Result<ResourceSourceView> updateSource(@PathVariable Long id,
                                                   @Valid @RequestBody ResourceSourceRequest request) {
        return Result.ok(crawlService.updateSource(id, request));
    }

    @PreAuthorize("hasAuthority('resource-source:manage')")
    @Operation(summary = "删除抓取来源")
    @DeleteMapping("/resource-sources/{id}")
    public Result<Void> deleteSource(@PathVariable Long id) {
        crawlService.deleteSource(id);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('resource-source:manage')")
    @Operation(summary = "立即同步全部启用的抓取来源")
    @PostMapping("/resource-sources/crawl")
    public Result<CrawlResult> crawlAll() {
        return Result.ok(crawlService.crawlAll());
    }

    @PreAuthorize("hasAuthority('resource-source:manage')")
    @Operation(summary = "立即同步指定抓取来源")
    @PostMapping("/resource-sources/{id}/crawl")
    public Result<CrawlResult> crawlOne(@PathVariable Long id) {
        return Result.ok(crawlService.crawlOne(id));
    }

    // ---------- 正版/付费资源目录 ----------

    @PreAuthorize("hasAuthority('paid-resource:manage')")
    @Operation(summary = "正版/付费资源列表（含已隐藏）")
    @GetMapping("/paid-resources")
    public Result<List<PaidResourceView>> paidResources() {
        return Result.ok(paidResourceService.listAdmin());
    }

    @PreAuthorize("hasAuthority('paid-resource:manage')")
    @Operation(summary = "新增正版/付费资源")
    @PostMapping("/paid-resources")
    public Result<PaidResourceView> createPaidResource(@Valid @RequestBody PaidResourceRequest request) {
        return Result.ok(paidResourceService.create(request));
    }

    @PreAuthorize("hasAuthority('paid-resource:manage')")
    @Operation(summary = "修改正版/付费资源")
    @PutMapping("/paid-resources/{id}")
    public Result<PaidResourceView> updatePaidResource(@PathVariable Long id,
                                                       @Valid @RequestBody PaidResourceRequest request) {
        return Result.ok(paidResourceService.update(id, request));
    }

    @PreAuthorize("hasAuthority('paid-resource:manage')")
    @Operation(summary = "删除正版/付费资源")
    @DeleteMapping("/paid-resources/{id}")
    public Result<Void> deletePaidResource(@PathVariable Long id) {
        paidResourceService.delete(id);
        return Result.ok();
    }
}
