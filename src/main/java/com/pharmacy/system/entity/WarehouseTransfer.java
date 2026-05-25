package com.pharmacy.system.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = false)
@TableName("warehouse_transfer")
public class WarehouseTransfer implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("transfer_no")
    private String transferNo;

    @TableField("source_warehouse_id")
    private Long sourceWarehouseId;

    @TableField("target_warehouse_id")
    private Long targetWarehouseId;

    @TableField("drug_id")
    private Long drugId;

    @TableField("batch_id")
    private Long batchId;

    @TableField("transfer_quantity")
    private Integer transferQuantity;

    @TableField("transfer_reason")
    private String transferReason;

    @TableField("transfer_status")
    private Byte transferStatus;
    @Version
    private Integer version;


    @TableLogic
    @TableField(value = "is_deleted")
    private Integer isDeleted;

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
    private String sourceWarehouseName;

    @TableField(exist = false)
    private String targetWarehouseName;

    @TableField(exist = false)
    private String batchNumber;
    @TableField(value = "operator_id", fill = FieldFill.INSERT)
    private Long operatorId;

    @TableField(value = "operator_name", fill = FieldFill.INSERT)
    private String operatorName;
}