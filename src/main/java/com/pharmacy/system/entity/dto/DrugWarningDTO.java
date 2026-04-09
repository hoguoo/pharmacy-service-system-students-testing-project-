package com.pharmacy.system.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "药品预警信息DTO")
public class DrugWarningDTO {

    @Schema(description = "预警ID")
    private Long id;

    @Schema(description = "药品ID")
    private Long drugId;

    @Schema(description = "药品名称 (从drug表关联查询)")
    private String drugName;

    @Schema(description = "药品编码 (从drug表关联查询)")
    private String drugCode;

    @Schema(description = "规格 (从drug表关联查询)")
    private String specification;

    @Schema(description = "预警类型")
    private Byte warningType;

    @Schema(description = "预警类型描述")
    private String warningTypeDesc;

    @Schema(description = "预警消息")
    private String warningMsg;

    @Schema(description = "预警时间")
    private LocalDateTime warningTime;

    @Schema(description = "是否已处理 (0:未处理, 1:已处理)")
    private Byte isProcessed;

    @Schema(description = "处理人 (如未来扩展，可从处理日志关联)")
    private String processedUser;

    @Schema(description = "处理时间")
    private LocalDateTime processedTime;



    // 处理人信息
    private Long processedBy;          // 处理人ID
    private String processedUsername;  // 处理人用户名
    private String processedRealName;  // 处理人真实姓名

    private String processRemark;      // 处理备注

    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    // 注意：表中没有 is_deleted 字段，因为DTO通常不返回已逻辑删除的数据
    // 关联查询时需自动过滤 is_deleted = 0 的记录
}