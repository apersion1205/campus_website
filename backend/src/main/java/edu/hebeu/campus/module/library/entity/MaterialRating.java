package edu.hebeu.campus.module.library.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("material_rating")
public class MaterialRating {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long materialId;
    private Long userId;
    private Integer score;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
