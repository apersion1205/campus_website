package edu.hebeu.campus.module.library.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("notice_source")
public class NoticeSource {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private String category;
    private String listUrl;
    private Integer enabled;
    private String crawlConfig;
    private LocalDateTime lastCrawlAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
