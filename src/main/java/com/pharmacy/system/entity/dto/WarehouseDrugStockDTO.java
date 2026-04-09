package com.pharmacy.system.entity.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Data
public class WarehouseDrugStockDTO {
    private Long warehouseId;
    private String warehouseCode;
    private String warehouseName;
    private String location;

    private Long drugId;
    private String drugCode;
    private String drugName;
    private String specification;
    private String unit;

    private Integer totalQuantity;
    private Integer safetyStock;
    private BigDecimal unitPrice;

    // 批次详情
    private List<Map<String, Object>> batchDetails;

    // 预警信息
    private List<Map<String, Object>> warnings;
}