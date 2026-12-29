package edu.hebeu.campus.module.auth.controller;

import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.auth.dto.PublicProfileDtos.PublicProfileView;
import edu.hebeu.campus.module.auth.service.PublicProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "用户主页")
@RestController
@RequestMapping("/api/v1/users")
public class PublicProfileController {

    private final PublicProfileService publicProfileService;

    public PublicProfileController(PublicProfileService publicProfileService) {
        this.publicProfileService = publicProfileService;
    }

    @Operation(summary = "用户公开主页（昵称、头像、签名、公开动态，不含隐私字段）")
    @GetMapping("/{id}/profile")
    public Result<PublicProfileView> profile(@PathVariable Long id) {
        return Result.ok(publicProfileService.profile(id));
    }
}
