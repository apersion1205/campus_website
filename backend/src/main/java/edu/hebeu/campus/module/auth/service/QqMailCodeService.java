package edu.hebeu.campus.module.auth.service;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.config.MailCodeProperties;
import edu.hebeu.campus.module.auth.dto.LoginCodeResponse;
import edu.hebeu.campus.module.auth.dto.MailCodeSentResponse;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.service.UserAccountService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;

/**
 * QQ 邮箱验证码登录：首次通过正方教务登录并绑定 QQ 号后，登录时向该 QQ 对应的 QQ 邮箱
 * （QQ号@qq.com）发送 6 位验证码，校验通过后签发一次性登录码完成登录。
 * 仅对已绑定且启用的 QQ 号发送验证码，并做冷却间隔、每小时次数与错误次数限制。
 */
@Service
public class QqMailCodeService {

    private static final Logger log = LoggerFactory.getLogger(QqMailCodeService.class);

    private static final String CODE_KEY = "auth:qqmail:code:";
    private static final String ATTEMPTS_KEY = "auth:qqmail:attempts:";
    private static final String COOLDOWN_KEY = "auth:qqmail:cooldown:";
    private static final String HOURLY_KEY = "auth:qqmail:hourly:";

    private final StringRedisTemplate redis;
    private final UserAccountService accountService;
    private final LoginCodeStore loginCodeStore;
    private final MailCodeMailer mailCodeMailer;
    private final MailCodeProperties properties;
    private final SecureRandom random = new SecureRandom();

    public QqMailCodeService(StringRedisTemplate redis,
                             UserAccountService accountService,
                             LoginCodeStore loginCodeStore,
                             MailCodeMailer mailCodeMailer,
                             MailCodeProperties properties) {
        this.redis = redis;
        this.accountService = accountService;
        this.loginCodeStore = loginCodeStore;
        this.mailCodeMailer = mailCodeMailer;
        this.properties = properties;
    }

    /** 是否已配置发件邮箱（未配置时前端提示暂不可用） */
    public boolean isEnabled() {
        return mailCodeMailer.isConfigured();
    }

    public MailCodeSentResponse sendLoginCode(String qqRaw) {
        String qq = normalizeQq(qqRaw);
        SysUser user = requireBoundUser(qq);
        accountService.requireActiveUser(user.getId());
        if (!mailCodeMailer.isConfigured()) {
            throw new BusinessException(ErrorCode.EXTERNAL_UNAVAILABLE,
                    "QQ 邮箱登录暂未配置发件邮箱，请联系管理员配置 MAIL_USERNAME 与 MAIL_PASSWORD");
        }
        Duration resendInterval = properties.resendIntervalOrDefault();
        Duration codeTtl = properties.codeTtlOrDefault();
        Boolean acquired = redis.opsForValue().setIfAbsent(COOLDOWN_KEY + qq, "1", resendInterval);
        if (!Boolean.TRUE.equals(acquired)) {
            throw new BusinessException(ErrorCode.TOO_MANY_REQUESTS, "验证码发送过于频繁，请稍后再试");
        }
        Long hourlyCount = redis.opsForValue().increment(HOURLY_KEY + qq);
        if (hourlyCount != null && hourlyCount == 1L) {
            redis.expire(HOURLY_KEY + qq, Duration.ofHours(1));
        }
        if (hourlyCount != null && hourlyCount > properties.maxPerHourOrDefault()) {
            redis.delete(COOLDOWN_KEY + qq);
            throw new BusinessException(ErrorCode.TOO_MANY_REQUESTS, "验证码发送次数过多，请 1 小时后再试");
        }
        String code = String.format("%06d", random.nextInt(1_000_000));
        String email = qq + "@qq.com";
        try {
            mailCodeMailer.sendLoginCode(email, code, codeTtl);
        } catch (Exception ex) {
            log.warn("发送 QQ 邮箱登录验证码失败 qq={}: {}", maskEmail(qq), ex.getMessage());
            redis.delete(COOLDOWN_KEY + qq);
            redis.delete(CODE_KEY + qq);
            redis.delete(ATTEMPTS_KEY + qq);
            throw new BusinessException(ErrorCode.EXTERNAL_UNAVAILABLE, "验证码邮件发送失败，请稍后重试");
        }
        redis.opsForValue().set(CODE_KEY + qq, code, codeTtl);
        redis.delete(ATTEMPTS_KEY + qq);
        return new MailCodeSentResponse(maskEmail(qq), (int) resendInterval.toSeconds(), (int) codeTtl.toSeconds());
    }

    public LoginCodeResponse login(String qqRaw, String codeRaw) {
        String qq = normalizeQq(qqRaw);
        SysUser user = requireBoundUser(qq);
        accountService.requireActiveUser(user.getId());
        String code = codeRaw == null ? "" : codeRaw.trim();
        if (!code.matches("[0-9]{6}")) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请输入 6 位数字验证码");
        }
        String stored = redis.opsForValue().get(CODE_KEY + qq);
        if (stored == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "验证码不存在或已过期，请重新获取");
        }
        Duration codeTtl = properties.codeTtlOrDefault();
        Long attempts = redis.opsForValue().increment(ATTEMPTS_KEY + qq);
        if (attempts != null && attempts == 1L) {
            redis.expire(ATTEMPTS_KEY + qq, codeTtl);
        }
        if (attempts != null && attempts > properties.maxVerifyAttemptsOrDefault()) {
            redis.delete(CODE_KEY + qq);
            redis.delete(ATTEMPTS_KEY + qq);
            throw new BusinessException(ErrorCode.TOO_MANY_REQUESTS, "验证码错误次数过多，请重新获取验证码");
        }
        if (!MessageDigest.isEqual(stored.getBytes(StandardCharsets.UTF_8), code.getBytes(StandardCharsets.UTF_8))) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "验证码错误");
        }
        redis.delete(CODE_KEY + qq);
        redis.delete(ATTEMPTS_KEY + qq);
        return new LoginCodeResponse(loginCodeStore.create(user.getId()));
    }

    private SysUser requireBoundUser(String qq) {
        SysUser user = accountService.findByQq(qq);
        if (user == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "该 QQ 号尚未绑定账号，请先使用正方教务账号登录并绑定 QQ 号");
        }
        return user;
    }

    private static String normalizeQq(String raw) {
        String qq = raw == null ? "" : raw.trim();
        if (!qq.matches("[1-9][0-9]{4,10}")) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "QQ 号应为 5-11 位数字且不以 0 开头");
        }
        return qq;
    }

    static String maskEmail(String qq) {
        if (qq.length() <= 4) {
            return qq.charAt(0) + "***@qq.com";
        }
        return qq.substring(0, 2) + "****" + qq.substring(qq.length() - 2) + "@qq.com";
    }
}
