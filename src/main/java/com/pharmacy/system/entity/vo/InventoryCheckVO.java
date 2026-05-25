package com.pharmacy.system.entity.vo;

import lombok.Data;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class InventoryCheckVO {
    private Long id;
    private String checkNo;
    private Long warehouseId;
    private String warehouseName;
    private Integer status;
    private String statusDesc;
    private Long operatorId;
    private String operatorName;
    private String remark;
    private LocalDateTime createTime;
    private List<InventoryCheckDetailVO> details;
}