package com.pharmacy.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import com.baomidou.mybatisplus.annotation.*;

/**
 * <p>
 * 药品批次表
 * </p>
 *
 * @author lazhu
 * @since 2026-01-07
 */
@Getter
@Setter
@TableName("drug_batch")
public class DrugBatch implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 批次号（生产批次）
     */
    @TableField("batch_number")
    private String batchNumber;

    /**
     * 药品ID（关联drug表）
     */
    @TableField("drug_id")
    private Long drugId;

    /**
     * 生产日期
     */
    @TableField("manufacture_date")
    private LocalDate manufactureDate;

    /**
     * 有效期至
     */
    @TableField("expiry_date")
    private LocalDate expiryDate;

    /**
     * 本批次入库数量
     */
    @TableField("quantity")
    private Integer quantity;

    /**
     * 供应商
     */
    @TableField("supplier")
    private String supplier;

    /**
     * 追溯码前缀（批次唯一）
     */
    @TableField("trace_code_prefix")
    private String traceCodePrefix;

    /**
     * 状态（1-在库，2-已出库）
     */
    @TableField("status")
    private Byte status;

    /**
     * 创建时间
     */
    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;
    @TableField("warehouse_id")
    private Long warehouseId;
    // 仓库ID
    @TableField("purchase_price")
    private BigDecimal purchasePrice;
    // 采购单价
    @TableField("stock_quantity")
    private Integer stockQuantity;
    // 当前库存数量
    @TableField("remark")
    private String remark;
    // 备注
    @TableLogic
    @TableField(value = "is_deleted")
    private Integer isDeleted;
    // 是否删除

    // 更新人
    @TableField(value = "updated_time", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedTime;
    // 更新时间
    @TableField(value = "created_by", fill = FieldFill.INSERT)
    private String createdBy;

    @TableField(value = "updated_by", fill = FieldFill.INSERT_UPDATE)
    private String updatedBy;
    @Version
    private Integer version;
}
