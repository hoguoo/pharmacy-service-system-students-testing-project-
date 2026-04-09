package com.pharmacy.system.entity.query;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
public class WarehouseStockQuery {
    private Integer pageNum = 1;
    private Integer pageSize = 10;
    private Long warehouseId;
    private String drugName;
    private String drugCode;
    private Integer minStock;
    private Integer maxStock;
    private Integer warningType; // 1-低于安全库存，2-高于最大库存
    private String orderBy = "stock_quantity";
    private String orderType = "desc";
    @Schema(description = "查询类型：page, detail, summary, capacity, distribution, value, full")
    private String type;
    @Schema(description = "药品ID")
    private Long drugId;
}