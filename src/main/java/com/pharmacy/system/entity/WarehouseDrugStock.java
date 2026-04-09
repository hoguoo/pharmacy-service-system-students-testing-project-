package com.pharmacy.system.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = false)
@TableName("warehouse_drug_stock")
public class WarehouseDrugStock  implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("warehouse_id")
    private Long warehouseId;

    @TableField("drug_id")
    private Long drugId;

    @TableField("stock_quantity")
    private Integer stockQuantity;

    @TableField("safety_stock")
    private Integer safetyStock;

    @TableField("max_stock")
    private Integer maxStock;

    @TableField("stock_value")
    private BigDecimal stockValue;

    @Version
    private Integer version;

    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(value = "update_time", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    // 关联信息（非表字段）
    @TableField(exist = false)
    private String drugName;

    @TableField(exist = false)
    private String drugCode;

    @TableField(exist = false)
    private String specification;

    @TableField(exist = false)
    private String warehouseName;

    @TableField(exist = false)
    private String warehouseCode;

    /**
     * 已锁定数量（创建调配单时锁定，完成时扣减并释放，取消时释放）
     */
    private Integer lockedQuantity;

}