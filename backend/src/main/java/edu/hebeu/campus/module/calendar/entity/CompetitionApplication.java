package edu.hebeu.campus.module.calendar.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("competition_application")
public class CompetitionApplication {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String title;

    private Long typeId;

    private String description;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    private String location;

    private String registerUrl;

    private Long applicantId;

    /** PENDING / APPROVED / REJECTED */
    private String status;

    private String reviewRemark;

    private Long reviewerId;

    private LocalDateTime reviewedAt;

    private Long competitionId;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
