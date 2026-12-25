package edu.hebeu.campus.module.library.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("material_attachment")
public class MaterialAttachment {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long materialId;
    private Long fileId;
    private Integer sortOrder;
}
