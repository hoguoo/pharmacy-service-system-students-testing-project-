package com.pharmacy.system.entity.dto;


import lombok.Data;
import java.math.BigDecimal;
import java.util.List;

@Data
public class PrescriptionReturnDTO {
    private Long prescriptionId;
    private String returnReason;
    private List<ReturnItem> items;

    @Data
    public static class ReturnItem {
        private Long prescriptionDetailId;
        private BigDecimal returnQuantity;
    }
}