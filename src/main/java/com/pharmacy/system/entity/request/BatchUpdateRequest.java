// src/main/java/com/pharmacy/system/entity/request/BatchUpdateRequest.java
package com.pharmacy.system.entity.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class BatchUpdateRequest {
    private String supplier;
    private String warehouseLocation;
    // 添加版本号字段

    @Min(value = 0, message = "版本号不能小于0")
    private Integer version;
    @DecimalMin(value = "0.00", message = "采购单价不能为负数")
    private BigDecimal purchasePrice;

    @Min(value = 0, message = "库存数量不能为负数")
    @JsonProperty("stock_quantity")
    private Integer stockQuantity;

    private Integer status;  // 状态：1-在库，2-已出库，3-已报损
    private String remark;
    private Integer quantity;

    @Future(message = "有效期至必须是未来日期")
    private LocalDate expiryDate;
    @PastOrPresent(message = "生产日期不能是未来日期")
    private LocalDate manufactureDate;
}