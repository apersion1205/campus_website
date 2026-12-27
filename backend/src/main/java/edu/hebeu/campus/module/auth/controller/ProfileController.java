package edu.hebeu.campus.module.auth.controller;

import edu.hebeu.campus.common.api.Result;
import edu.hebeu.campus.module.auth.dto.ProfileUpdateRequest;
import edu.hebeu.campus.module.auth.dto.UserMeResponse;
import edu.hebeu.campus.module.auth.service.ProfileService;
import edu.hebeu.campus.security.LoginUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "个人资料")
@RestController
@RequestMapping("/api/v1/users/me")
public class ProfileController {

    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @Operation(summary = "修改个人资料（昵称、QQ 号、个性签名）")
    @PutMapping
    public Result<UserMeResponse> updateProfile(@AuthenticationPrincipal LoginUser principal,
                                                @Valid @RequestBody ProfileUpdateRequest request) {
        return Result.ok(profileService.updateProfile(principal.id(), request));
    }

    @Operation(summary = "上传头像（multipart：file，jpg/png/gif/webp，≤5MB）")
    @PostMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<UserMeResponse> uploadAvatar(@AuthenticationPrincipal LoginUser principal,
                                               @RequestParam("file") MultipartFile file) {
        return Result.ok(profileService.updateAvatar(principal.id(), file));
    }
}
