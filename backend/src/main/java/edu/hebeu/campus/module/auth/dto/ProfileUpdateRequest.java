package edu.hebeu.campus.module.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 个人资料修改请求：昵称、QQ 号、个性签名。
 */
public record ProfileUpdateRequest(
        @NotBlank(message = "昵称不能为空") @Size(max = 32, message = "昵称不超过 32 字") String nickname,
        @Pattern(regexp = "^\\s*$|^[1-9][0-9]{4,10}$", message = "QQ 号应为 5-11 位数字且不以 0 开头") String qq,
        @Size(max = 200, message = "个性签名不超过 200 字") String signature,
        Boolean showCollegeMajor,
        Boolean showActivity) {

        /** 兼容旧调用：不修改隐私开关 */
        public ProfileUpdateRequest(String nickname, String qq, String signature) {
            this(nickname, qq, signature, null, null);
        }
    }
