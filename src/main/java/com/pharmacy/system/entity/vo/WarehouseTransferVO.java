package com.pharmacy.system.entity.vo;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class WarehouseTransferVO {
    private Long id;
    private String transferNo;
    private Long sourceWarehouseId;
    private String sourceWarehouseName;
    private Long targetWarehouseId;
    private String targetWarehouseName;
    private Long drugId;
    private String drugName;
    private String drugCode;
    private Long batchId;
    private String batchNumber;
    private Integer transferQuantity;
    private String transferReason;
    private Byte transferStatus;
    private Long operatorId;
    private String operatorName;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    // 状态描述
    private String statusDesc;
}