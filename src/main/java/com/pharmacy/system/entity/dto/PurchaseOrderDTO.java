package com.pharmacy.system.entity.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class PurchaseOrderDTO {
    private Long id;
    private String orderNo;
    private String supplierName;
    private String supplierContact;
    private String supplierPhone;
    private BigDecimal totalAmount;
    private Integer status;
    private String statusDesc;
    private LocalDateTime expectedDeliveryTime;
    private LocalDateTime completionTime;
    private String createdByName;
    private LocalDateTime createTime;
    private String remark;
    private List<PurchaseOrderDetailDTO> details;

    @Data
    public static class PurchaseOrderDetailDTO {
        private Long id;
        private Long drugId;
        private String drugCode;
        private String drugName;
        private String specification;
        private String unit;
        private Integer quantity;
        private BigDecimal unitPrice;
        private BigDecimal amount;
        private Integer receivedQuantity;
        private String remark;
        private Long warehouseId;
        private String warehouseName;
    }
}