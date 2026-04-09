package com.pharmacy.system.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 药品变动记录实体类
 * 用于记录药品的新建、删除等操作
 */
@Data
@EqualsAndHashCode(callSuper = false)
@TableName("drug_change_log")
@Schema(description = "药品变动记录")
public class DrugChangeLog implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "主键ID")
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Schema(description = "药品ID")
    private Long drugId;

    @Schema(description = "药品编码")
    private String drugCode;

    @Schema(description = "药品名称")
    private String drugName;

    @Schema(description = "变动类型：1-新增 2-删除 3-信息变更 4-逻辑删除 5-逻辑恢复")
    private Byte changeType;

    @Schema(description = "变动前信息(JSON格式)")
    private String beforeChange;

    @Schema(description = "变动后信息(JSON格式)")
    private String afterChange;

    @Schema(description = "操作人ID")
    @TableField(value = "operator_id", fill = FieldFill.INSERT)
    private Long operatorId;

    @Schema(description = "操作人姓名")
    @TableField(value = "operator_name", fill = FieldFill.INSERT)
    private String operatorName;


    @Schema(description = "操作时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime operationTime;

    @Schema(description = "备注")
    private String remark;


}