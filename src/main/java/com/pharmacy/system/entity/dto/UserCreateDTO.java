package com.pharmacy.system.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 创建用户DTO
 */
@Data
public class UserCreateDTO {
    @NotBlank(message = "用户名不能为空")
    @Pattern(regexp = "^[a-zA-Z][a-zA-Z0-9_]{2,19}$",
            message = "用户名格式错误：字母开头，允许字母数字下划线，长度3-20")
    private String username;

    @Size(min = 6, message = "密码至少6位")
    private String password;

    @NotBlank(message = "真实姓名不能为空")
    @Size(max = 50, message = "真实姓名最多50字符")
    private String realName;

    @NotNull(message = "角色ID不能为空")
    private Long roleId;
    private String department;
    private Byte status;
}