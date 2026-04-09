package com.pharmacy.system.entity.dto;

import lombok.Data;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;

@Data
public class PurchaseOrderUpdateDTO {
    @NotNull(message = "订单ID不能为空")
    private Long id;

    private String supplierName;
    private String supplierContact;
    private String supplierPhone;
    private LocalDateTime expectedDeliveryTime;
    private String remark;
    private Integer status;           // 允许直接修改状态，但需校验合法性
}