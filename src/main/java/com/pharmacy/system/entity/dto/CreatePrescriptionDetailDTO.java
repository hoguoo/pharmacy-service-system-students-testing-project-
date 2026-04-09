package com.pharmacy.system.entity.dto;

import jakarta.validation.constraints.*;
import lombok.Data;


import java.math.BigDecimal;

@Data
public class CreatePrescriptionDetailDTO {

    @NotNull(message = "药品ID不能为空")
    private Long drugId;

    @NotBlank(message = "药品名称不能为空")
    private String drugName;

    @NotBlank(message = "规格不能为空")
    private String specification;

    @NotBlank(message = "单位不能为空")
    private String unit;

    @NotNull(message = "单价不能为空")
    @DecimalMin(value = "0.01", message = "单价必须大于0")
    private BigDecimal unitPrice;

    @NotNull(message = "数量不能为空")
    @DecimalMin(value = "0.01", message = "数量必须大于0")
    private BigDecimal quantity;

    private String dosage;
    private String frequency;
    private String usageMethod;
    private Integer duration;
    private BigDecimal totalDose;
    private String remark;
}