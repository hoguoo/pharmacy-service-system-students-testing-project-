package com.pharmacy.system.entity.dto;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

// PrescriptionDrugDTO.java
@Data

public class PrescriptionDrugDTO {

    private Long drugId;


    private String drugCode;


    private String drugName;


    private String genericName;


    private String tradeName;


    private String specification;


    private String unit;


    private Integer drugType;


    private String drugTypeName;


    private Integer prescriptionType;


    private BigDecimal unitPrice;


    private BigDecimal quantity;


    private BigDecimal totalAmount;


    private String manufacturer;


    private String remark;
}