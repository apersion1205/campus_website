package edu.hebeu.campus.module.auth.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * QQ 邮箱验证码邮件发送器。发件账号通过 MAIL_USERNAME / MAIL_PASSWORD（SMTP 授权码）配置。
 */
@Component
public class MailCodeMailer {

    private final JavaMailSender mailSender;
    private final String username;
    private final String password;

    public MailCodeMailer(JavaMailSender mailSender,
                          @Value("${spring.mail.username:}") String username,
                          @Value("${spring.mail.password:}") String password) {
        this.mailSender = mailSender;
        this.username = username == null ? "" : username.trim();
        this.password = password == null ? "" : password.trim();
    }

    /** 发件邮箱与授权码是否已配置 */
    public boolean isConfigured() {
        return !username.isEmpty() && !password.isEmpty();
    }

    public void sendLoginCode(String toEmail, String code, Duration ttl) {
        if (!isConfigured()) {
            throw new IllegalStateException("邮件服务未配置");
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(username);
        message.setTo(toEmail);
        message.setSubject("【校园门户】登录验证码");
        long minutes = Math.max(1, ttl.toMinutes());
        message.setText("您的校园门户登录验证码为：" + code + "，" + minutes + " 分钟内有效。\n\n"
                + "如非本人操作，请忽略本邮件，切勿将验证码告知他人。");
        mailSender.send(message);
    }
}
