package com.pharmacy.system.entity.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 批量状态更新DTO
 */
@Data
public class BatchStatusDTO {
    @NotEmpty(message = "用户ID列表不能为空")
    private List<Long> ids;

    @NotNull(message = "状态不能为空")
    private Byte status;
}