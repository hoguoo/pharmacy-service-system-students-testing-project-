package com.pharmacy.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.Version;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 药品库存预警表实体类（贴合大纲「库存预警流程」要求）
 */
@Data
public class DrugWarning implements Serializable  {
    /** 主键ID */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 药品ID */
    private Long drugId;

    /** 预警类型（1-库存低于安全库存） */
    private Byte warningType;

    /** 预警信息 */
    private String warningMsg;

    /** 预警时间（默认当前时间） */
    private LocalDateTime warningTime = LocalDateTime.now();

    /** 是否处理（0-未处理，1-已处理） */
    private Byte isProcessed = 0;

    /** 逻辑删除（0-未删，1-已删） */
    @TableLogic
    private Byte isDeleted = 0;
    private Long processedBy;      // 处理人ID
    private LocalDateTime processedTime; // 处理时间
    private String processRemark;  // 处理备注
    @Schema(description = "仓库ID，NULL表示药品总库存预警")
    private Long warehouseId;

    @Version
    private Integer version;
}
