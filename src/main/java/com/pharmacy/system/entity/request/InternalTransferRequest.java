package com.pharmacy.system.entity.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;



@Data
public class InternalTransferRequest {
    @NotNull(message = "源仓库ID不能为空")
    private Long sourceWarehouseId;

    @NotNull(message = "目标仓库ID不能为空")
    private Long targetWarehouseId;

    @NotNull(message = "药品ID不能为空")
    private Long drugId;

    @NotNull(message = "调配数量不能为空")
    @Min(value = 1, message = "调配数量必须大于0")
    private Integer transferQuantity;

    @NotNull(message = "源批次ID不能为空")
    private Long sourceBatchId;

    private Long targetBatchId; // 可选，不传则自动选择或创建

    private String reason;
    private String operatorRemark;
    private String operatorName; // 从SecurityUtil获取
}