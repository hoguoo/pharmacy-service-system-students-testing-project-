package com.pharmacy.system.common.enums;
import lombok.Getter;
/**
 * 采购订单状态枚举
 */
@Getter
public enum PurchaseOrderStatus {
    PENDING(0, "待处理"),
    APPROVED(1, "已确认"),
    PARTIALLY_RECEIVED(2, "部分收货"),
    COMPLETED(3, "已完成"),
    CANCELLED(4, "已取消");

    private final int code;
    private final String description;

    PurchaseOrderStatus(int code, String description) {
        this.code = code;
        this.description = description;
    }

    public int getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    public static PurchaseOrderStatus fromCode(int code) {
        for (PurchaseOrderStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new IllegalArgumentException("无效的采购订单状态码: " + code);
    }
}