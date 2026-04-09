package com.pharmacy.system.entity;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 批量更新库存请求类
 */
@Getter
@Setter
public class StockUpdateRequest implements Serializable  {

    private Integer stockQuantity; // 新库存数量

    // 默认构造函数不再需要显式编写，Lombok 会自动生成
    @NotNull(message = "药品ID不能为空")
    @Schema(description = "药品ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long drugId;

    @NotNull(message = "新库存数量不能为空")
    @Schema(description = "新库存数量（相对或绝对值，根据业务逻辑定）", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer newQuantity;

    @Schema(description = "关联批次ID（可选，用于记录明细）")
    private Long batchId;

    @Schema(description = "变动原因（如：盘点调整、报损、入库等）")
    private String reason;

    @Schema(description = "单价（可选，记录变动时的成本）")
    private BigDecimal unitPrice;

    @Schema(description = "操作类型（IN/OUT，或由服务层根据数量正负推断）")
    private String movementType;
    @Schema(description = "版本号用于乐观锁")

    @Min(value = 0, message = "版本号不能小于0")
    private Integer version;  // 添加版本号字段
}
