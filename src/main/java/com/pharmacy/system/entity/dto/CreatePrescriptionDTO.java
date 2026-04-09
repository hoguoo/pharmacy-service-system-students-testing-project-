package com.pharmacy.system.entity.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;
import org.hibernate.validator.constraints.Range;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
public class CreatePrescriptionDTO {

    @NotNull(message = "医生ID不能为空")
    private Long doctorId;

    @NotBlank(message = "患者姓名不能为空")
    private String patientName;

    @NotNull(message = "患者年龄不能为空")
    @Min(value = 0, message = "患者年龄不能小于0")
    private Integer patientAge;

    @NotNull(message = "患者性别不能为空")
    @Range(min = 0, max = 2, message = "患者性别值无效")
    private Integer patientGender;

    private BigDecimal patientWeight;
    private BigDecimal patientHeight;
    private String allergyHistory;

    @NotBlank(message = "诊断不能为空")
    @Size(max = 500, message = "诊断不能超过500字符")
    private String diagnosis;

    private String department;

    @NotNull(message = "处方日期不能为空")
    @FutureOrPresent(message = "处方日期不能是过去日期")
    private LocalDate prescriptionDate;

    @Min(value = 1, message = "有效期不能小于1天")
    @Max(value = 30, message = "有效期不能超过30天")
    private Integer validDays = 3;

    @Size(max = 500, message = "备注不能超过500字符")
    private String remark;
    private Long patientId; // 患者ID，如果传了此字段则优先使用患者表信息
    @NotEmpty(message = "处方明细不能为空")
    @Valid
    private List<CreatePrescriptionDetailDTO> details;
}
