package com.pharmacy.system.entity.vo;

import lombok.Data;
import java.math.BigDecimal;

@Data
public class DrugStockDistributionVO {
    private Long warehouseId;
    private String warehouseName;
    private Integer stockQuantity;
    private Integer safetyStock;
    private Integer maxStock;
    private BigDecimal stockValue;
    private Boolean isBelowSafety;
    private Boolean isAboveMax;
}