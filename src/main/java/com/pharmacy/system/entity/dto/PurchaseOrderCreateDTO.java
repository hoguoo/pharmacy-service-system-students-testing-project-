package com.pharmacy.system.entity.dto;

import lombok.Data;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class PurchaseOrderCreateDTO {

    @NotEmpty(message = "供应商名称不能为空")
    @Size(max = 100, message = "供应商名称长度不能超过100")
    private String supplierName;

    @Size(max = 50, message = "联系人长度不能超过50")
    private String supplierContact;

    @Size(max = 20, message = "联系电话长度不能超过20")
    private String supplierPhone;

    private LocalDateTime expectedDeliveryTime;

    private String remark;

    @NotEmpty(message = "采购明细不能为空")
    private List<PurchaseOrderDetailItem> items;

    @Data
    public static class PurchaseOrderDetailItem {
        @NotNull(message = "目标仓库ID不能为空")
        private Long warehouseId;
        @NotNull(message = "药品ID不能为空")
        private Long drugId;

        @Positive(message = "采购数量必须大于0")
        private Integer quantity;

        @NotNull(message = "采购单价不能为空")
        @Positive(message = "采购单价必须大于0")
        private BigDecimal unitPrice;

        private String remark;
    }
}