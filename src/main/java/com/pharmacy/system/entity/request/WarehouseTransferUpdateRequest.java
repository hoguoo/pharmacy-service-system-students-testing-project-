package com.pharmacy.system.entity.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class WarehouseTransferUpdateRequest {
    @NotNull(message = "目标仓库ID不能为空")
    private Long targetWarehouseId;

    @NotNull(message = "调配数量不能为空")
    @Positive(message = "调配数量必须大于0")
    private Integer transferQuantity;

    private String transferReason;
}