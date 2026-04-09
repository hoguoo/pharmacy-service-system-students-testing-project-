package com.pharmacy.system.entity.query;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class WarehouseTransferQuery {
    private Integer pageNum = 1;
    private Integer pageSize = 10;
    private String transferNo;
    private Long sourceWarehouseId;
    private Long targetWarehouseId;
    private Long drugId;
    private Byte transferStatus;
    private String drugName;
    private String drugCode;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private String operatorName;
    private String orderBy = "create_time";
    private String orderType = "desc";
}