package edu.hebeu.campus.module.calendar.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("course_schedule")
public class CourseSchedule {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String name;

    private String teacher;

    private String location;

    /** 1-7 表示周一到周日 */
    private Integer weekday;

    private Integer startSection;

    private Integer endSection;

    private Integer startWeek;

    private Integer endWeek;

    /** ALL / ODD / EVEN */
    private String weekType;

    private BigDecimal credit;

    /** EXAM / ASSESS / OTHER / UNDECIDED */
    private String assessmentType;

    private Integer hours;

    /** MANUAL / JW_IMPORT */
    private String source;

    private String jwCourseId;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}
