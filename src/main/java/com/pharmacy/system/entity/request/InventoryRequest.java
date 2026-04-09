package com.pharmacy.system.entity.request;

import jakarta.validation.constraints.NotNull;
import lombok.Data;



@Data
public class InventoryRequest {
    @NotNull(message = "仓库ID不能为空")
    private Long warehouseId;

    private String remark;
}