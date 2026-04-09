package com.pharmacy.system.entity.dto;


import lombok.Data;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;
import java.util.List;

@Data
public class PurchaseReceiptDTO {
    @NotNull(message = "订单ID不能为空")
    private Long orderId;

    // 收货明细：可以只收部分，所以需要指定每个药品的收货数量
    private List<ReceiptItem> items;

    @Data
    public static class ReceiptItem {
        @NotNull(message = "明细ID不能为空")
        private Long detailId;

        @NotNull(message = "收货数量不能为空")
        @Positive(message = "收货数量必须大于0")
        private Integer receivedQuantity;

        // 批次信息：生产日期、有效期、供应商（可选，默认使用订单供应商）
        private LocalDate manufactureDate;
        private LocalDate expiryDate;
        private String batchNumber;   // 如不传，自动生成批次号
        private String remark;         // 批次备注
    }
}