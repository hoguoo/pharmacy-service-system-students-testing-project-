package com.pharmacy.system.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Schema(description = "药品信息快照")
public class DrugSnapshotVO {

    @Schema(description = "药品ID")
    private Long id;

    @Schema(description = "药品编码")
    private String drugCode;

    @Schema(description = "药品名称")
    private String name;

    @Schema(description = "商品名")
    private String tradeName;

    @Schema(description = "规格")
    private String specification;

    @Schema(description = "生产厂家")
    private String manufacturer;

    @Schema(description = "药品类型")
    private Byte drugType;

    @Schema(description = "处方类型")
    private Byte prescriptionType;

    @Schema(description = "单价")
    private BigDecimal unitPrice;

    @Schema(description = "库存数量")
    private Integer stockQuantity;

    @Schema(description = "安全库存")
    private Integer safetyStock;

    @Schema(description = "状态: 1-正常, 0-停用")
    private Byte status;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

    @Schema(description = "删除标识")
    private Integer isDeleted;

    @Schema(description = "版本号")
    private Integer version;

    @Schema(description = "当前批次ID")
    private Long currentBatchId;

    @Schema(description = "有效期至")
    private LocalDate expiryDate;

    @Schema(description = "仓库ID")
    private Long warehouseId;

    @Schema(description = "最小库存")
    private Integer minStock;

    @Schema(description = "最大库存")
    private Integer maxStock;

    @Schema(description = "单位")
    private String unit;

    @Schema(description = "创建人")
    private String createdBy;

    @Schema(description = "更新人")
    private String updatedBy;
}