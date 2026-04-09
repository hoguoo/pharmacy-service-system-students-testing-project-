package com.pharmacy.system.entity.vo;

import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class WarehouseDrugStockVO {
    private Long id;
    private Long warehouseId;
    private Long drugId;
    private String drugName;
    private String drugCode;
    private String specification;
    private String warehouseName;
    private String warehouseCode;
    private Integer stockQuantity;
    private Integer safetyStock;
    private Integer maxStock;
    private BigDecimal stockValue;
    private Integer version;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    // 计算字段
    private Boolean isBelowSafety;
    private Boolean isAboveMax;
    private BigDecimal unitPrice;
}