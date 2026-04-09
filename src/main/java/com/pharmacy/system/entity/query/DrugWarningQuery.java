package com.pharmacy.system.entity.query;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import jakarta.validation.constraints.Min;
import java.time.LocalDateTime;

@Data
@Schema(description = "药品预警查询参数")
public class DrugWarningQuery {

    @Schema(description = "药品ID")
    private Long drugId;

    @Schema(description = "预警类型 (1:低于安全库存, 2:高于最大库存, 3:缺货, 4:接近安全库存, 5:低于最小库存, 6:已过期, 7:30天内过期, 8:90天内过期)")
    private Byte warningType;

    @Schema(description = "是否已处理 (0:未处理, 1:已处理)")
    private Byte isProcessed;

    @Schema(description = "药品名称 (模糊查询)")
    private String drugName;

    @Schema(description = "药品编码 (模糊查询)")
    private String drugCode;

    @Schema(description = "预警开始时间")
    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime startTime;

    @Schema(description = "预警结束时间")
    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime endTime;

    @Schema(description = "页码", defaultValue = "1")
    @Min(value = 1, message = "页码最小为1")
    private Integer pageNum = 1;

    @Schema(description = "每页条数", defaultValue = "10")
    @Min(value = 1, message = "每页条数最小为1")
    private Integer pageSize = 10;

    @Schema(description = "排序字段", allowableValues = {"warning_time", "warning_type"}, defaultValue = "warning_time")
    private String orderBy = "warning_time";

    @Schema(description = "排序方式", allowableValues = {"asc", "desc"}, defaultValue = "desc")
    private String orderType = "desc";
    private Long warehouseId;
}