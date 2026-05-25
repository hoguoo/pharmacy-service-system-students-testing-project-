package com.pharmacy.system.entity.vo;

import lombok.Data;

@Data
public class InventoryCheckDetailVO {
    private Long id;
    private Long drugId;
    private String drugName;
    private String drugCode;
    private Long batchId;
    private String batchNumber;
    private Integer bookQuantity;
    private Integer actualQuantity;
    private Integer difference;
    private String remark;
}