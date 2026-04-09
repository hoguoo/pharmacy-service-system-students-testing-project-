package com.pharmacy.system.entity.query;

import lombok.Data;

@Data
public class WarehouseQuery {
    private Integer pageNum = 1;
    private Integer pageSize = 10;
    private String warehouseCode;
    private String warehouseName;
    private Byte status;
    private String manager;
    private String orderBy = "create_time";
    private String orderType = "desc";
}