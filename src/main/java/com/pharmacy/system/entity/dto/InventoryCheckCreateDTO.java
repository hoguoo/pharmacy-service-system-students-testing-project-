package com.pharmacy.system.entity.dto;

import lombok.Data;

import java.util.List;

@Data
public class InventoryCheckCreateDTO {
    private List<Long> batchIds;
    private Long warehouseId;
    private String remark;
}