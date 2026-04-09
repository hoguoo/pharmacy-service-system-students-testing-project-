package com.pharmacy.system.service;

import com.pharmacy.system.entity.SysUser;
import com.baomidou.mybatisplus.extension.service.IService;
import java.util.List;
/**
 * <p>
 * 系统用户表 服务类
 * </p>
 *
 * @author lazhu
 * @since 2026-01-07
 */
public interface SysUserService extends IService<SysUser> {
    // 基础查询方法
    SysUser getUserByUsername(String username);
    boolean isUsernameExists(String username);
    List<SysUser> getUsersByRoleId(Long roleId);

    // 增强的业务方法（带异常处理）
    SysUser createUserWithValidation(SysUser user);
    boolean updateUserWithValidation(SysUser user);
    boolean changePasswordWithValidation(Long userId, String oldPassword, String newPassword);
    boolean resetPasswordWithValidation(Long userId, String newPassword);
    boolean updateUserStatusWithValidation(Long userId, Byte status);
    SysUser authenticateWithValidation(String username, String password);
    boolean updateBatchStatus(List<Long> userIds, Byte status);
}
