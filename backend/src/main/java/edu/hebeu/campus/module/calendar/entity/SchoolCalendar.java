package edu.hebeu.campus.module.calendar.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("school_calendar")
public class SchoolCalendar {

    @TableId(type = IdType.AUTO)
    private Long id;

    private LocalDate date;

    /** HOLIDAY 假期 / WORKDAY 调休工作日 */
    private String dayType;

    private String name;

    private String remark;

    private Long createdBy;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
