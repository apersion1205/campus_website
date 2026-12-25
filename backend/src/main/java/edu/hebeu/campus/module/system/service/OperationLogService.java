package edu.hebeu.campus.module.system.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import edu.hebeu.campus.common.api.PageResult;
import edu.hebeu.campus.module.system.dto.AdminDtos.OperationLogView;
import edu.hebeu.campus.module.system.entity.SysOperationLog;
import edu.hebeu.campus.module.system.mapper.SysOperationLogMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 后台操作审计日志：记录管理端写操作（操作人、动作、对象、IP、时间），支持分页查询。
 */
@Service
public class OperationLogService {

    private static final Logger log = LoggerFactory.getLogger(OperationLogService.class);

    private final SysOperationLogMapper mapper;
    private final ObjectMapper objectMapper;

    public OperationLogService(SysOperationLogMapper mapper, ObjectMapper objectMapper) {
        this.mapper = mapper;
        this.objectMapper = objectMapper;
    }

    /** 记录一条操作日志；失败只告警，不影响业务请求 */
    public void record(Long operatorId, String operatorName, String action, String targetType, String targetId,
                       String detail, String ip) {
        try {
            SysOperationLog entry = new SysOperationLog();
            entry.setOperatorId(operatorId);
            entry.setOperatorName(truncate(operatorName, 64));
            entry.setAction(truncate(action, 64));
            entry.setTargetType(truncate(targetType, 64));
            entry.setTargetId(truncate(targetId, 64));
            // detail 列为 JSON 类型：将文本详情序列化为 JSON 字符串写入
            entry.setDetail(detail == null ? null : objectMapper.writeValueAsString(truncate(detail, 1000)));
            entry.setIp(truncate(ip, 64));
            mapper.insert(entry);
        } catch (Exception ex) {
            log.warn("记录操作日志失败 action={}: {}", action, ex.getMessage());
        }
    }

    public PageResult<OperationLogView> list(Long operatorId, long page, long size) {
        Page<SysOperationLog> pageParam = new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 50));
        var query = Wrappers.<SysOperationLog>lambdaQuery()
                .orderByDesc(SysOperationLog::getCreatedAt, SysOperationLog::getId);
        if (operatorId != null) {
            query.eq(SysOperationLog::getOperatorId, operatorId);
        }
        IPage<SysOperationLog> result = mapper.selectPage(pageParam, query);
        return new PageResult<>(result.getRecords().stream()
                .map(e -> new OperationLogView(e.getId(), e.getOperatorId(), e.getOperatorName(), e.getAction(),
                        e.getTargetType(), e.getTargetId(), e.getDetail(), e.getIp(), e.getCreatedAt()))
                .toList(), result.getTotal(), result.getCurrent(), result.getSize());
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
