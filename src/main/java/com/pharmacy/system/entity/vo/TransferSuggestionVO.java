package com.pharmacy.system.entity.vo;



import lombok.Data;

@Data
public class TransferSuggestionVO {
    private Long drugId;
    private String drugName;
    private Long sourceWarehouseId;
    private String sourceWarehouseName;
    private Long targetWarehouseId;
    private String targetWarehouseName;
    private Integer transferQuantity;
    private Integer deficit;          // 缺货数量
    private Integer availableStock;   // 目标仓库可用库存（富余量）
}