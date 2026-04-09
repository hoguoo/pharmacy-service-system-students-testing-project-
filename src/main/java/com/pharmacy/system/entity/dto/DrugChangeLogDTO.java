package com.pharmacy.system.entity.dto;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "药品变动记录DTO")
public class DrugChangeLogDTO {

    @Schema(description = "药品ID")
    private Long drugId;

    @Schema(description = "药品编码")
    private String drugCode;

    @Schema(description = "药品名称")
    private String drugName;

    @Schema(description = "变动类型")
    private Byte changeType;

    @Schema(description = "变动类型名称")
    private String changeTypeName;

    @Schema(description = "操作人姓名")
    @TableField(value = "operator_name", fill = FieldFill.INSERT)
    private String operatorName;

    @Schema(description = "操作人id")
    @TableField(value = "operator_id", fill = FieldFill.INSERT)
    private String operatorId;

    @Schema(description = "操作时间")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime operationTime;

    @Schema(description = "备注")
    private String remark;
    @Schema(description = "变动记录ID")
    private Long id;
}