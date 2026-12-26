package edu.hebeu.campus.module.library.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("resource_source")
public class ResourceSource {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    /** GITHUB_REPO / GITHUB_SEARCH / URL */
    private String sourceType;
    /** 仓库 owner/repo、GitHub 搜索查询或直接文件 URL */
    private String target;
    /** 来源许可证说明（直接 URL 来源由管理员填写） */
    private String license;
    private Integer enabled;
    private Integer autoApprove;
    private Integer maxItems;
    private LocalDateTime lastSyncAt;
    private String lastResult;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
