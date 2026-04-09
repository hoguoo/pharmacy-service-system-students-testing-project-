package com.pharmacy.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.io.Serializable;
import java.time.LocalDateTime;
import lombok.Data;

import com.baomidou.mybatisplus.annotation.TableField;

import com.baomidou.mybatisplus.annotation.*;
/**
 *
 * @TableName inventory_movement
 */
@TableName(value ="inventory_movement")
@Data
public class InventoryMovement implements Serializable  {
    /**
     *
     */
    @TableId(type = IdType.AUTO)
    private Long id;
    @TableField("transfer_no")
    private String transferNo;
    /**
     *
     */
    private Object movementType;
    @TableField(value = "operator_name", fill = FieldFill.INSERT)
    private String operatorName;

    /**
     *
     */
    private Integer qty;           // 移动数量
    private Long batchId;          // 批次ID
    private Long fromWarehouseId;  // 来源仓库ID
    private Long toWarehouseId;    // 目标仓库ID
    private Long orderId;          // 订单ID
    @TableField(value = "created_by", fill = FieldFill.INSERT)
    private String createdBy;
    private Long patientId;        // 患者ID
    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;
    // 新增的处方号字段
    @TableField("prescription_no")
    private String prescriptionNo;  // 处方号
    @TableField(value = "operator_id", fill = FieldFill.INSERT)
    private Long operatorId;
    private String reason; // 出库原因（新增字段，用于记录报损原因等）
    @TableField(value = "updated_time", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedTime;
    /**
     *
     */
    private LocalDateTime movementDate;

    /**
     *
     */
    private String remarks;
        // 新增：操作人ID

    @Override
    public boolean equals(Object that) {
        if (this == that) {
            return true;
        }
        if (that == null) {
            return false;
        }
        if (getClass() != that.getClass()) {
            return false;
        }
        InventoryMovement other = (InventoryMovement) that;
        return (this.getId() == null ? other.getId() == null : this.getId().equals(other.getId()))
            && (this.getMovementType() == null ? other.getMovementType() == null : this.getMovementType().equals(other.getMovementType()))
            && (this.getQty() == null ? other.getQty() == null : this.getQty().equals(other.getQty()))
            && (this.getBatchId() == null ? other.getBatchId() == null : this.getBatchId().equals(other.getBatchId()))
            && (this.getFromWarehouseId() == null ? other.getFromWarehouseId() == null : this.getFromWarehouseId().equals(other.getFromWarehouseId()))
            && (this.getToWarehouseId() == null ? other.getToWarehouseId() == null : this.getToWarehouseId().equals(other.getToWarehouseId()))
            && (this.getOrderId() == null ? other.getOrderId() == null : this.getOrderId().equals(other.getOrderId()))
            && (this.getPatientId() == null ? other.getPatientId() == null : this.getPatientId().equals(other.getPatientId()))
            && (this.getOperatorId() == null ? other.getOperatorId() == null : this.getOperatorId().equals(other.getOperatorId()))
            && (this.getMovementDate() == null ? other.getMovementDate() == null : this.getMovementDate().equals(other.getMovementDate()))
            && (this.getRemarks() == null ? other.getRemarks() == null : this.getRemarks().equals(other.getRemarks()));
    }

    @Override
    public int hashCode() {
        final int prime = 31;
        int result = 1;
        result = prime * result + ((getId() == null) ? 0 : getId().hashCode());
        result = prime * result + ((getMovementType() == null) ? 0 : getMovementType().hashCode());
        result = prime * result + ((getQty() == null) ? 0 : getQty().hashCode());
        result = prime * result + ((getBatchId() == null) ? 0 : getBatchId().hashCode());
        result = prime * result + ((getFromWarehouseId() == null) ? 0 : getFromWarehouseId().hashCode());
        result = prime * result + ((getToWarehouseId() == null) ? 0 : getToWarehouseId().hashCode());
        result = prime * result + ((getOrderId() == null) ? 0 : getOrderId().hashCode());
        result = prime * result + ((getPatientId() == null) ? 0 : getPatientId().hashCode());
        result = prime * result + ((getOperatorId() == null) ? 0 : getOperatorId().hashCode());
        result = prime * result + ((getMovementDate() == null) ? 0 : getMovementDate().hashCode());
        result = prime * result + ((getRemarks() == null) ? 0 : getRemarks().hashCode());
        return result;
    }

    @Override
    public String toString() {
        String sb = getClass().getSimpleName() +
                " [" +
                "Hash = " + hashCode() +
                ", id=" + id +
                ", movementType=" + movementType +
                ", qty=" + qty +
                ", batchId=" + batchId +
                ", fromWarehouseId=" + fromWarehouseId +
                ", toWarehouseId=" + toWarehouseId +
                ", orderId=" + orderId +
                ", patientId=" + patientId +
                ", operatorId=" + operatorId +
                ", movementDate=" + movementDate +
                ", remarks=" + remarks +
                "]";
        return sb;
    }
}