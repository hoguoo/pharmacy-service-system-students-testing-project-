package com.pharmacy.system.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;


import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class WarehouseDTO {
    private Long id;

    @NotBlank(message = "仓库编码不能为空")
    @Pattern(regexp = "^[A-Z0-9]{3,20}$", message = "仓库编码必须是3-20位大写字母和数字")
    private String warehouseCode;

    @NotBlank(message = "仓库名称不能为空")
    private String warehouseName;

    private String location;

    @NotNull(message = "仓库容量不能为空")
    private Integer capacity;

    private Byte status = 1; // 1-正常，2-停用，3-盘点中

    private String manager;

    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;

    private String remark;

    // 统计信息
    private Integer currentQuantity;
    private Integer availableCapacity;
    private Integer drugCount;
    private Integer batchCount;
    private BigDecimal usageRate;

    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private String createdBy;
    private String updatedBy;
}