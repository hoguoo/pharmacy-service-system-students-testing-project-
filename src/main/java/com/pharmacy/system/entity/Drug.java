package com.pharmacy.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;
import com.baomidou.mybatisplus.annotation.Version;
import java.time.LocalDate;

import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.*;

/**
 * <p>
 * 药品表
 * </p>
 *
 * @author lazhu
 * @since 2026-01-07
 */
@Getter
@Setter
@TableName("drug")
public class Drug implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 药品编码（唯一）
     */
    @NotBlank(message = "药品编码drugCode不能为空，且不能是空白字符（如空格）")
    private String drugCode;

    /**
     * 药品通用名
     */
    @NotBlank(message = "药品名称name不能为空，且不能是空白字符（如空格）")
    private String name;

    /**
     * 商品名
     */
    @TableField("trade_name")
    private String tradeName;

    /**
     * 规格（如0.25g*24粒）
     */
    @TableField("specification")
    private String specification;
    /**
     * 单位：盒
     */
    @TableField("unit")
    private String unit;
    /**
     * 生产厂家
     */
    @TableField("manufacturer")
    private String manufacturer;

    /**
     * 药品类型（1-处方药，2-非处方药）
     */
    @TableField("prescription_type")
    @NotNull(message = "处方类型prescriptionType不能为空（1-处方药，2-非处方药）")
    @Min(value = 1, message = "处方类型只能是1（处方药）或2（非处方药）") // 新增
    @Max(value = 2, message = "处方类型只能是1（处方药）或2（非处方药）") // 新增
    private Byte prescriptionType;

    /**
     * 处方类型（1-西药，2-中药，3-中成药）
     */
    @TableField("drug_type")
    @NotNull(message = "药品类型drugType不能为空（1-西药，2-中药，3-中成药）")
    @Min(value = 1, message = "药品类型只能是1（西药）、2（中药）、3（中成药）") // 新增
    @Max(value = 3, message = "药品类型只能是1（西药）、2（中药）、3（中成药）") // 新增
    private Byte drugType;

    /**
     * 单价
     */
    @NotNull(message = "单价不能为空")
    @DecimalMin(value = "0.0", inclusive = true, message = "单价必须 ≥ 0")
    private BigDecimal unitPrice;

    /**
     * 库存数量
     */
    @NotNull(message = "库存不能为空")
    @Min(value = 0, message = "库存数量stockQuantity不能为负数，最小值为0")
    private Integer stockQuantity;

    /**
     * 安全库存（低于此值预警）
     */
    @TableField("safety_stock")
    private Integer safetyStock;

    /**
     * 状态（0-禁用，1-启用）
     */
    @TableField("status")
    private Byte status;

    /**
     * 创建时间
     */
    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /**
     * 更新时间
     */
    @TableField(value = "update_time", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
    /**
     * 逻辑删除
     */
    @TableLogic // MyBatis-Plus自动识别逻辑删除
    @TableField(value = "is_deleted")
    private Integer isDeleted; // 0=未删除，1=已删除（数据库需新增该字段）
    @Version  // 乐观锁，版本号字段
    private Integer version;
    @TableField("current_batch_id")
    private Long currentBatchId;
    // 当前批次ID
    @TableField("expiry_date")
    private LocalDate expiryDate;
    // 最近效期
    @TableField("warehouse_id")
    private Long warehouseId;
    // 仓库ID

    @TableField("min_stock")
    private Integer minStock;  // 最小库存

    @TableField("max_stock")
    private Integer maxStock;  // 最大库存

    // 操作人字段 - 添加自动填充
    @TableField(value = "created_by", fill = FieldFill.INSERT)
    private String createdBy;

    @TableField(value = "updated_by", fill = FieldFill.INSERT_UPDATE)
    private String updatedBy;





}
