package com.pharmacy.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

import com.pharmacy.system.entity.dto.DrugBatchDTO;
import lombok.Data;

import com.baomidou.mybatisplus.annotation.TableLogic;

import com.baomidou.mybatisplus.annotation.TableField;


import com.baomidou.mybatisplus.annotation.*;

import lombok.EqualsAndHashCode;


/**
 * 仓库信息实体类
 */
@Data
@EqualsAndHashCode(callSuper = false)
@TableName("warehouse")
public class Warehouse  implements Serializable  {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("warehouse_code")
    private String warehouseCode;

    @TableField("warehouse_name")
    private String warehouseName;

    private String location;
    private Integer capacity;
    private Byte status;

    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    private String manager;
    private String phone;
    private String remark;
    private Integer currentQuantity;  // 新增：当前库存数量
    @TableField(updateStrategy = FieldStrategy.NEVER, insertStrategy = FieldStrategy.NEVER)
    private Integer availableCapacity;

    @TableLogic
    @TableField(value = "is_deleted")
    private Integer isDeleted;

    @TableField(value = "update_time", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableField(value = "created_by", fill = FieldFill.INSERT)
    private String createdBy;

    @TableField(value = "updated_by", fill = FieldFill.INSERT_UPDATE)
    private String updatedBy;
    // 关联信息
    @TableField(exist = false)
    private List<DrugBatchDTO> drugBatches;

    @TableField(exist = false)
    private List<WarehouseDrugStock> drugStocks;
    @Version
    private Integer version;
}