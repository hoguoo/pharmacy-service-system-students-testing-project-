package com.pharmacy.system.entity.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;


@Data
public class WarehouseStockUpdateRequest {
    @NotNull(message = "仓库ID不能为空")
    private Long warehouseId;

    @NotNull(message = "药品ID不能为空")
    private Long drugId;

    @NotNull(message = "库存数量不能为空")
    @Min(value = 0, message = "库存数量不能小于0")
    private Integer stockQuantity;

    @NotNull(message = "版本号不能为空")
    private Integer version;

    private Boolean isIncrement = false; // true-增量更新，false-绝对更新
}