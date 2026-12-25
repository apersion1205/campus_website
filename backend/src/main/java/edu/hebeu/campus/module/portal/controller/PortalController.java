package edu.hebeu.campus.module.portal.controller;

import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.portal.entity.ServiceLink;
import edu.hebeu.campus.module.portal.service.ServiceLinkService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "公共-主页")
@RestController
@RequestMapping("/api/v1/public")
public class PortalController {

    private final ServiceLinkService serviceLinkService;

    public PortalController(ServiceLinkService serviceLinkService) {
        this.serviceLinkService = serviceLinkService;
    }

    @Operation(summary = "启用的常用服务入口列表")
    @GetMapping("/services")
    public Result<List<ServiceLink>> services() {
        return Result.ok(serviceLinkService.listEnabled());
    }
}
