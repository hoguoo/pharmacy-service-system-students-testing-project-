// src/main/java/com/pharmacy/system/entity/dto/DrugBatchDTO.java
package com.pharmacy.system.entity.dto;

import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class DrugBatchDTO {
    private Long id;
    private String batchNumber;           // 批次号
    private Long drugId;                  // 药品ID
    private String drugName;              // 药品名称
    private String drugCode;              // 药品编码
    private String specification;         // 规格
    private LocalDate manufactureDate;    // 生产日期
    private LocalDate expiryDate;         // 有效期至
    private Integer quantity;             // 入库数量
    private Integer stockQuantity;        // 当前库存
    private String supplier;              // 供应商
    private BigDecimal purchasePrice;     // 采购单价
    private BigDecimal unitPrice;         // 销售单价（从drug表获取）
    private String traceCodePrefix;       // 追溯码前缀
    private Integer status;               // 状态：1-在库，2-已出库，3-已报损
    private String statusDesc;            // 状态描述
    private LocalDateTime createTime;     // 创建时间
    private LocalDateTime updatedTime;     // 更新时间
    private Long warehouseId;             // 仓库ID
    private String warehouseName;         // 仓库名称
    private String warehouseCode;         // 仓库编码
    private String remark;                // 备注
    private Integer warningDays;          // 距离过期天数
    private String warningLevel;
    // 添加药品安全库存字段，用于前端显示
    private Integer safetyStock;

}