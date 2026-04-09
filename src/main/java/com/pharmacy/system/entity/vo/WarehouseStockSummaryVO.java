package com.pharmacy.system.entity.vo;

import lombok.Data;
import java.math.BigDecimal;

@Data
public class WarehouseStockSummaryVO {
    private Integer totalDrugs;
    private Integer totalQuantity;
    private BigDecimal totalValue;
    private Integer belowSafetyStock;
    private Integer aboveMaxStock;
}