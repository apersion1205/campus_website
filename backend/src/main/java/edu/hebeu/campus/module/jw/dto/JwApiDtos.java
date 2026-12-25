package edu.hebeu.campus.module.jw.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * 教务查询接口的请求/响应 DTO。
 */
public final class JwApiDtos {

    private JwApiDtos() {
    }

    /** 学年学期 */
    public record JwTerm(Integer xnm, Integer xqm, String name) {
    }

    /** 教务适配层状态与当前用户的绑定状态 */
    public record JwStatus(String mode, String adapter, boolean requiresBinding, boolean bound, boolean autoSync,
                           LocalDateTime lastSyncAt, LocalDateTime sessionExpireAt, JwTerm currentTerm) {
    }

    public record JwBindRequest(
            @Size(max = 32) String username,
            @NotBlank(message = "教务密码不能为空") @Size(max = 128) String password) {
    }

    public record JwAutoSyncRequest(@NotNull(message = "enabled 不能为空") Boolean enabled) {
    }

    public record JwImportResult(int imported) {
    }
}
