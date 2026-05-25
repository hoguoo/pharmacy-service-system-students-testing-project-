// src/main/java/com/pharmacy/system/common/enums/PrescriptionStatus.java
package com.pharmacy.system.common.enums;

import lombok.Getter;

@Getter
public enum PrescriptionStatus {
    PENDING_REVIEW(1, "待审核"),
    APPROVED(2, "审核通过"),
    REJECTED(3, "审核驳回"),
    DISPENSED(4, "已发药"),
    CANCELED(5, "已作废"),
    PARTIAL_RETURN(6, "部分退货"),
    FULL_RETURN(7, "全部退货");

    private final Integer code;
    private final String description;

    PrescriptionStatus(Integer code, String description) {
        this.code = code;
        this.description = description;
    }

    public static PrescriptionStatus getByCode(Integer code) {
        for (PrescriptionStatus status : values()) {
            if (status.getCode().equals(code)) {
                return status;
            }
        }
        return null;
    }
}