package com.pharmacy.system.entity.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 用户状态DTO
 */
@Data
public class StatusDTO {
    @NotNull(message = "状态不能为空")
    private Byte status;
}