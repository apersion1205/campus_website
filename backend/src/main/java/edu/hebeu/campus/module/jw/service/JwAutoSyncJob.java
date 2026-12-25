package edu.hebeu.campus.module.jw.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 每日定时同步开启"考试安排自动更新"的用户的教务考试（默认每天 07:00，可通过 campus.jw.auto-sync-cron 配置）。
 */
@Component
public class JwAutoSyncJob {

    private static final Logger log = LoggerFactory.getLogger(JwAutoSyncJob.class);

    private final JwService jwService;

    public JwAutoSyncJob(JwService jwService) {
        this.jwService = jwService;
    }

    @Scheduled(cron = "${campus.jw.auto-sync-cron:0 0 7 * * *}")
    public void syncExams() {
        int synced = jwService.autoSyncAll();
        if (synced > 0) {
            log.info("教务考试自动同步完成：成功 {} 人", synced);
        }
    }
}
