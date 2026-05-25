package com.pharmacy.system.entity.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class PurchaseSuggestionDTO {
    private Long drugId;
    private String drugCode;
    private String drugName;
    private String specification;
    private String unit;
    private Integer currentStock;          // 当前库存
    private Integer safetyStock;           // 安全库存
    private Integer suggestedQuantity;     // 建议采购量（安全库存 - 当前库存，若为负则取0）
    private BigDecimal unitPrice;           // 采购单价（从药品信息带出，可修改）
    private Double predictedUsage;
    private Long warehouseId;
    private String warehouseName;
}
