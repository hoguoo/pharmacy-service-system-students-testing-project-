package com.pharmacy.system.entity.dto;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;


@Data
public class WarehouseTransferRequest {
    @NotNull(message = "源仓库ID不能为空")
    private Long sourceWarehouseId;

    @NotNull(message = "目标仓库ID不能为空")
    private Long targetWarehouseId;

    @NotNull(message = "药品ID不能为空")
    private Long drugId;

    private Long batchId;

    @NotNull(message = "调配数量不能为空")
    @Min(value = 1, message = "调配数量必须大于0")
    private Integer transferQuantity;

    private String transferReason;

    @TableField(value = "operator_id", fill = FieldFill.INSERT)
    private Long operatorId;

    @TableField(value = "operator_name", fill = FieldFill.INSERT)
    private String operatorName;
}