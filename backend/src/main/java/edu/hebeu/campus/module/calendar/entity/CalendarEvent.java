package edu.hebeu.campus.module.calendar.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("calendar_event")
public class CalendarEvent {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String title;

    /** EXAM 考试 / MAKEUP 补考 / CUSTOM 自定义 */
    private String eventType;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    private String location;

    private String remark;

    /** MANUAL 手动 / JW_IMPORT 教务导入 */
    private String source;

    private String jwEventId;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}
