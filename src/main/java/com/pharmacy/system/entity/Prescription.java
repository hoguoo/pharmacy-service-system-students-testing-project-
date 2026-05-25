// src/main/java/com/pharmacy/system/entity/Prescription.java
package com.pharmacy.system.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.EqualsAndHashCode;


import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@EqualsAndHashCode(callSuper = false)
@TableName("prescription")
public class Prescription implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @NotBlank(message = "处方编号不能为空")
    @TableField("prescription_no")
    private String prescriptionNo;

    @NotNull(message = "医生ID不能为空")
    @TableField("doctor_id")
    private Long doctorId;

    @NotBlank(message = "患者姓名不能为空")
    @Size(max = 50, message = "患者姓名不能超过50个字符")
    @TableField("patient_name")
    private String patientName;

    @NotNull(message = "患者年龄不能为空")
    @Min(value = 0, message = "患者年龄不能小于0")
    @Max(value = 150, message = "患者年龄不能超过150")
    @TableField("patient_age")
    private Integer patientAge;

    @NotNull(message = "患者性别不能为空")
    @TableField("patient_gender")
    private Integer patientGender;

    @DecimalMin(value = "0", message = "患者体重不能小于0")
    @TableField("patient_weight")
    private BigDecimal patientWeight;

    @DecimalMin(value = "0", message = "患者身高不能小于0")
    @TableField("patient_height")
    private BigDecimal patientHeight;

    @TableField("allergy_history")
    private String allergyHistory;

    @NotBlank(message = "诊断结果不能为空")
    @Size(max = 500, message = "诊断结果不能超过500个字符")
    @TableField("diagnosis")
    private String diagnosis;

    @Size(max = 50, message = "就诊科室不能超过50个字符")
    @TableField("department")
    private String department;

    @NotNull(message = "处方日期不能为空")
    @TableField(value = "prescription_date",fill = FieldFill.INSERT)
    private LocalDate prescriptionDate;

    @Min(value = 1, message = "处方有效期不能小于1天")
    @TableField("valid_days")
    private Integer validDays = 3;

    @NotNull(message = "处方状态不能为空")
    @TableField("status")
    private Integer status;

    @TableField("audit_report")
    private String auditReport;

    @TableField("audit_pharmacist_id")
    private Long auditPharmacistId;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @TableField("audit_time")
    private LocalDateTime auditTime;

    @TableField("dispense_pharmacist_id")
    private Long dispensePharmacistId;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @TableField("dispense_time")
    private LocalDateTime dispenseTime;

    @DecimalMin(value = "0", message = "总金额不能小于0")
    @TableField("total_amount")
    private BigDecimal totalAmount;

    @Size(max = 500, message = "备注不能超过500个字符")
    @TableField("remark")
    private String remark;

    @TableField("created_by")
    private String createdBy;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @TableField(value = "created_time",fill = FieldFill.INSERT)
    private LocalDateTime createdTime;

    @TableField("updated_by")
    private String updatedBy;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @TableField(value = "updated_time",fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedTime;

    @TableField(exist = false)
    private List<PrescriptionDetail> details;

    @TableField(exist = false)
    private String doctorName;

    @TableField(exist = false)
    private String auditPharmacistName;

    @TableField(exist = false)
    private String dispensePharmacistName;

    private Long patientId;
    @Version
    private Integer version;            // 版本号（乐观锁）
}