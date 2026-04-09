package com.pharmacy.system.entity.vo;

import lombok.Data;
import java.math.BigDecimal;

@Data
public class WarehouseCapacityVO {
    private Long warehouseId;
    private String warehouseName;
    private Integer capacity;
    private Integer currentQuantity;
    private Integer availableCapacity;
    private BigDecimal usageRate;
    private String usageLevel; // 正常、警告、危险
}