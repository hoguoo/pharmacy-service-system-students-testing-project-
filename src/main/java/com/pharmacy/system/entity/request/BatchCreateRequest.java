// src/main/java/com/pharmacy/system/entity/request/BatchCreateRequest.java
package com.pharmacy.system.entity.request;

import lombok.Data;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class BatchCreateRequest {
    @NotNull(message = "药品ID不能为空")
    private Long drugId;


    private String batchNumber;

    @NotNull(message = "生产日期不能为空")
    private LocalDate manufactureDate;

    @NotNull(message = "有效期至不能为空")
    @Future(message = "有效期至必须是未来日期")
    private LocalDate expiryDate;

    @NotNull(message = "入库数量不能为空")
    @Min(value = 1, message = "入库数量必须大于0")
    private Integer quantity;

    @NotNull(message = "仓库ID不能为空")
    private Long warehouseId;

    @DecimalMin(value = "0.00", message = "采购单价不能为负数")
    private BigDecimal purchasePrice;

    private String supplier;
    private String remark;
}