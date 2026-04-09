package com.pharmacy.system.entity.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Data
public class WarehouseStockDTO {
    private Long warehouseId;
    private String warehouseCode;
    private String warehouseName;
    private Integer currentQuantity;
    private Integer capacity;
    private Integer availableCapacity;
    private Integer drugCount;
    private Integer batchCount;
    private Integer expiredStock;
    private Integer expiringSoonStock;
    private Integer lowStockDrugCount;
    private BigDecimal usageRate;

    // 按药品分类统计
    private List<Map<String, Object>> drugStockDetails;

    // 预警信息
    private List<Map<String, Object>> warnings;
}