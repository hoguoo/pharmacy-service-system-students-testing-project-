package com.pharmacy.system.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pharmacy.system.common.Result;
import com.pharmacy.system.entity.dto.UserDTO;
import com.pharmacy.system.entity.dto.UserCreateDTO;
import com.pharmacy.system.entity.dto.ChangePasswordDTO;
import com.pharmacy.system.entity.dto.ResetPasswordDTO;
import com.pharmacy.system.entity.dto.StatusDTO;
import com.pharmacy.system.entity.SysUser;
import com.pharmacy.system.service.SysUserService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import com.pharmacy.system.security.JwtTokenUtil;
import com.pharmacy.system.entity.dto.LoginResponseDTO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import com.pharmacy.system.entity.dto.*;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import com.pharmacy.system.common.utils.*;
import com.pharmacy.system.entity.dto.*;

import org.springframework.web.bind.annotation.*;



/**
 * 用户控制器 - 完整CRUD
 */
@RestController
@RequestMapping("/api/sys-user")
public class SysUserController {

    @Resource
    private SysUserService sysUserService;
    @Autowired
    private JwtTokenUtil jwtTokenUtil;
    // 1. 分页查询
    @GetMapping("/page")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
    public Result<Page<SysUser>> page(
            @RequestParam(defaultValue = "1") @Min(1) Integer current,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) Integer size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long roleId,
            @RequestParam(required = false) @Min(0) @Max(1) Integer status) {

        Page<SysUser> page = new Page<>(current, size);
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<>();

        if (keyword != null && !keyword.trim().isEmpty()) {
            wrapper.like(SysUser::getUsername, keyword)
                    .or()
                    .like(SysUser::getRealName, keyword);
        }

        if (roleId != null) {
            wrapper.eq(SysUser::getRoleId, roleId);
        }

        if (status != null) {
            wrapper.eq(SysUser::getStatus, status.byteValue());
        }

        wrapper.orderByDesc(SysUser::getCreateTime);

        Page<SysUser> result = sysUserService.page(page, wrapper);
        // 隐藏密码字段
        result.getRecords().forEach(user -> user.setPassword(null));
        return Result.success(result);
    }

    // 2. 根据ID查询
    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
    public Result<SysUser> getById(@PathVariable @NotNull(message = "用户ID不能为空") Long id) {
        SysUser user = sysUserService.getById(id);
        if (user == null) {
            return Result.fail("用户不存在");
        }
        user.setPassword(null); // 隐藏密码
        return Result.success(user);
    }

    // 3. 创建新用户
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')") // 只有管理员可以创建用户
    public Result<SysUser> create(@Valid @RequestBody UserCreateDTO userDTO) {
        // 转换DTO为实体
        SysUser user = convertToEntity(userDTO);
        SysUser createdUser = sysUserService.createUserWithValidation(user);
        createdUser.setPassword(null); // 隐藏密码
        return Result.success(createdUser);
    }

    // 4. 更新用户信息
    @PutMapping
    @PreAuthorize("hasRole('ADMIN') or #userDTO.id == authentication.principal.id")
    public Result<SysUser> update(@Valid @RequestBody UserDTO userDTO) {
        // 检查用户是否存在
        SysUser existingUser = sysUserService.getById(userDTO.getId());
        if (existingUser == null) {
            return Result.fail("用户不存在");
        }

        // 转换并更新
        SysUser user = convertToEntity(userDTO);
        boolean success = sysUserService.updateUserWithValidation(user);
        if (success) {
            SysUser updatedUser = sysUserService.getById(user.getId());
            updatedUser.setPassword(null);
            return Result.success(updatedUser);
        }
        return Result.error("更新用户失败");
    }

    // 5. 删除用户
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> delete(@PathVariable @NotNull(message = "用户ID不能为空") Long id) {
        // 不能删除自己
        // Long currentUserId = getCurrentUserId(); // 需要实现获取当前用户ID的方法

        boolean success = sysUserService.removeById(id);
        if (success) {
            return Result.success();
        }
        return Result.error("删除用户失败");
    }

    // 6. 修改密码（需要旧密码和新密码）
    @PutMapping("/{id}/password")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
    public Result<Void> changePassword(
            @PathVariable @NotNull(message = "用户ID不能为空") Long id,
            @Valid @RequestBody ChangePasswordDTO request) {

        boolean success = sysUserService.changePasswordWithValidation(
                id,
                request.getOldPassword(),
                request.getNewPassword()
        );
        if (success) {
            return Result.success();
        }
        return Result.error("密码修改失败");
    }

    // 7. 重置密码（管理员操作，不需要旧密码）
    @PutMapping("/{id}/reset-password")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> resetPassword(
            @PathVariable @NotNull(message = "用户ID不能为空") Long id,
            @Valid @RequestBody ResetPasswordDTO request) {

        boolean success = sysUserService.resetPasswordWithValidation(id, request.getNewPassword());
        if (success) {
            return Result.success();
        }
        return Result.error("密码重置失败");
    }

    // 8. 启用/禁用用户
    @PutMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> updateStatus(
            @PathVariable @NotNull(message = "用户ID不能为空") Long id,
            @Valid @RequestBody StatusDTO request) {

        boolean success = sysUserService.updateUserStatusWithValidation(id, request.getStatus());
        if (success) {
            return Result.success();
        }
        return Result.error("状态更新失败");
    }

    // 9. 根据角色查询用户
    @GetMapping("/by-role/{roleId}")
    public Result<List<SysUser>> getUsersByRole(
            @PathVariable @NotNull(message = "角色ID不能为空") Long roleId) {

        List<SysUser> users = sysUserService.getUsersByRoleId(roleId);
        users.forEach(user -> user.setPassword(null)); // 隐藏密码
        return Result.success(users);
    }

    // 11. 用户登录（保持原样）
    @PostMapping("/login")
    public Result<LoginResponseDTO> login(@Valid @RequestBody LoginDTO request) {
        SysUser user = sysUserService.authenticateWithValidation(request.getUsername(), request.getPassword());
        String token = jwtTokenUtil.generateToken(user.getUsername(), user.getId());

        LoginResponseDTO response = new LoginResponseDTO(
                user.getId(),
                user.getUsername(),
                user.getRealName(),
                token,
                user.getDepartment(),
                user.getRoleId()
        );
        response.setDepartment(user.getDepartment());
        response.setRoleId(user.getRoleId());
        return Result.success(response);
    }


   // @GetMapping("/my-info")
   // public Result<SysUser> getMyInfo() {
   //     Long currentUserId = SecurityUtil.getCurrentUserId();
   //     if (currentUserId == null) {
   //         return Result.fail("未登录或登录已过期");
   //     }

    //    SysUser user = sysUserService.getById(currentUserId);
    //    if (user == null) {
    //        return Result.fail("用户不存在");
    //    }

    //    user.setPassword(null); // 隐藏密码
    //    return Result.success(user);
    //}

    // 修改当前用户接口，使用安全上下文
    @GetMapping("/current")
    public Result<SysUser> getCurrentUser() {
        Long currentUserId = SecurityUtil.getCurrentUserId();
        if (currentUserId == null) {
            return Result.fail("未登录或登录已过期");
        }

        SysUser user = sysUserService.getById(currentUserId);
        if (user == null) {
            return Result.fail("用户不存在");
        }

        user.setPassword(null); // 隐藏密码
        return Result.success(user);
    }
    // 13. 批量删除用户（新增功能）
//    @DeleteMapping("/batch")
//    public Result<Void> batchDelete(@RequestBody List<Long> ids) {
//        if (ids == null || ids.isEmpty()) {
//            return Result.fail("请选择要删除的用户");
//        }
//
//        boolean success = sysUserService.removeByIds(ids);
//        if (success) {
//            return Result.success();
//        }
//        return Result.error("批量删除失败");
//    }
//
//    // 14. 批量更新状态（新增功能）
//    @PutMapping("/batch/status")
//    public Result<Void> batchUpdateStatus(@Valid @RequestBody BatchStatusDTO request) {
//        boolean success = sysUserService.updateBatchStatus(request.getIds(), request.getStatus());
//        if (success) {
//            return Result.success();
//        }
//        return Result.error("批量更新状态失败");
//    }
    @PostMapping("/batch")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> batchOperation(@RequestParam String action,
                                       @RequestBody List<Long> ids,
                                       @RequestParam(required = false) Byte status) {
        if ("delete".equals(action)) {
            boolean success = sysUserService.removeByIds(ids);
            return success ? Result.success() : Result.error("批量删除失败");
        } else if ("updateStatus".equals(action)) {
            if (status == null) {
                return Result.fail("状态不能为空");
            }
            boolean success = sysUserService.updateBatchStatus(ids, status);
            return success ? Result.success() : Result.error("批量更新状态失败");
        } else {
            return Result.fail("无效的操作类型，可选值：delete, updateStatus");
        }
    }
    // 辅助方法：DTO转实体
    private SysUser convertToEntity(UserDTO dto) {
        SysUser user = new SysUser();
        user.setId(dto.getId());
        user.setUsername(dto.getUsername());
        user.setRealName(dto.getRealName());
        user.setDepartment(dto.getDepartment());
        user.setRoleId(dto.getRoleId());
        user.setStatus(dto.getStatus());
        return user;
    }

    private SysUser convertToEntity(UserCreateDTO dto) {
        SysUser user = new SysUser();
        user.setUsername(dto.getUsername());
        user.setPassword(dto.getPassword());
        user.setRealName(dto.getRealName());
        user.setDepartment(dto.getDepartment());
        user.setRoleId(dto.getRoleId());
        user.setStatus(dto.getStatus());
        return user;
    }
}