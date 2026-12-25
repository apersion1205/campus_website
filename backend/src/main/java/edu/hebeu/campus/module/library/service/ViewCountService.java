package edu.hebeu.campus.module.library.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import edu.hebeu.campus.module.library.entity.Material;
import edu.hebeu.campus.module.library.mapper.MaterialMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * 资料浏览计数：热点资料详情页的浏览自增先写入 Redis 计数器（避免高并发下对同一行 UPDATE 造成行锁争用），
 * 定时任务批量回写到 material.view_count。Redis 异常时静默降级（不阻断详情展示）。
 */
@Service
public class ViewCountService {

    private static final Logger log = LoggerFactory.getLogger(ViewCountService.class);
    private static final String KEY_PREFIX = "view:material:";

    private final StringRedisTemplate redisTemplate;
    private final MaterialMapper materialMapper;

    public ViewCountService(StringRedisTemplate redisTemplate, MaterialMapper materialMapper) {
        this.redisTemplate = redisTemplate;
        this.materialMapper = materialMapper;
    }

    /** 记录一次浏览并返回当前尚未回写的累计次数 */
    public long increment(Long materialId) {
        if (materialId == null) {
            return 0;
        }
        try {
            Long value = redisTemplate.opsForValue().increment(KEY_PREFIX + materialId);
            return value == null ? 0 : value;
        } catch (Exception ex) {
            log.warn("资料浏览计数写入 Redis 失败 materialId={}: {}", materialId, ex.getMessage());
            return 0;
        }
    }

    /** 将 Redis 中的增量批量回写到数据库 */
    @Scheduled(fixedDelayString = "${campus.view.flush-ms:60000}", initialDelayString = "${campus.view.flush-initial-delay-ms:30000}")
    public void flush() {
        try (Cursor<String> cursor = redisTemplate.scan(ScanOptions.scanOptions().match(KEY_PREFIX + "*").count(200).build())) {
            while (cursor.hasNext()) {
                String key = cursor.next();
                String raw = redisTemplate.opsForValue().getAndDelete(key);
                if (raw == null) {
                    continue;
                }
                long delta;
                try {
                    delta = Long.parseLong(raw);
                } catch (NumberFormatException ex) {
                    continue;
                }
                Long materialId;
                try {
                    materialId = Long.valueOf(key.substring(KEY_PREFIX.length()));
                } catch (NumberFormatException ex) {
                    continue;
                }
                if (delta > 0) {
                    materialMapper.update(null, Wrappers.<Material>lambdaUpdate()
                            .eq(Material::getId, materialId)
                            .setSql("view_count = view_count + {0}", delta));
                }
            }
        } catch (Exception ex) {
            log.warn("回写资料浏览计数失败: {}", ex.getMessage());
        }
    }
}
