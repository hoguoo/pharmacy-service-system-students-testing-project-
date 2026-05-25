package com.pharmacy.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.pharmacy.system.common.BusinessException;
import com.pharmacy.system.common.UserException;
import com.pharmacy.system.common.utils.RetryHelper;
import com.pharmacy.system.entity.SysUser;
import com.pharmacy.system.mapper.SysUserMapper;
import com.pharmacy.system.service.SysUserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.*;
import lombok.extern.slf4j.Slf4j;

import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@Transactional(rollbackFor = Exception.class)
public class SysUserServiceImpl extends ServiceImpl<SysUserMapper, SysUser> implements SysUserService {

    private final PasswordEncoder passwordEncoder;

    @Autowired
    public SysUserServiceImpl(PasswordEncoder passwordEncoder) {
        this.passwordEncoder = passwordEncoder;
    }

    // 基础查询方法
    @Override
    public SysUser getUserByUsername(String username) {
        if (!StringUtils.hasText(username)) {
            throw new IllegalArgumentException("用户名不能为空");
        }

        LambdaQueryWrapper<SysUser> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(SysUser::getUsername, username.trim());
        return this.getOne(queryWrapper);
    }

    @Override
    public boolean isUsernameExists(String username) {
        if (!StringUtils.hasText(username)) {
            return false;
        }

        LambdaQueryWrapper<SysUser> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(SysUser::getUsername, username.trim());
        return this.count(queryWrapper) > 0;
    }

    @Override
    public boolean updateBatchStatus(List<Long> userIds, Byte status) {
        if (userIds == null || userIds.isEmpty()) {
            throw new IllegalArgumentException("用户ID列表不能为空");
        }

        if (status == null || (status != 0 && status != 1)) {
            throw new IllegalArgumentException("状态值无效（0-禁用，1-启用）");
        }

        log.info("批量更新用户状态: IDs={}, Status={}", userIds, status);

        // 使用重试机制处理乐观锁冲突
        return RetryHelper.retryOnOptimisticLock(() -> {
            // 每次重试都重新获取最新用户列表
            List<SysUser> users = this.listByIds(userIds);
            if (users.size() != userIds.size()) {
                throw UserException.userNotFound();
            }

            // 批量更新状态
            users.forEach(user -> {
                user.setStatus(status);
                user.setUpdateTime(LocalDateTime.now());
            });

            boolean success = this.updateBatchById(users);
            if (!success) {
                // 触发重试
                throw new OptimisticLockingFailureException("批量更新状态失败，版本冲突");
            }
            return true;
        }, 3);
    }

    @Override
    public List<SysUser> getUsersByRoleId(Long roleId) {
        if (roleId == null || roleId <= 0) {
            throw new IllegalArgumentException("角色ID无效");
        }

        LambdaQueryWrapper<SysUser> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(SysUser::getRoleId, roleId)
                .eq(SysUser::getStatus, 1)
                .orderByDesc(SysUser::getCreateTime);
        return this.list(queryWrapper);
    }

    // ========== 增强的业务方法（带异常处理）==========

    @Override
    public SysUser createUserWithValidation(SysUser user) {
        log.info("开始创建用户: {}", user.getUsername());
        // 1. 参数验证
        validateUserForCreate(user);

        // 2. 检查用户名是否存在
        if (isUsernameExists(user.getUsername())) {
            log.warn("创建用户失败: 用户名已存在 - {}", user.getUsername());
            throw UserException.usernameExists();
        }

        // 3. 密码加密和验证
        String rawPassword = user.getPassword();
        if (!StringUtils.hasText(rawPassword)) {
            rawPassword = "123456"; // 默认密码
            log.info("使用默认密码: {}", user.getUsername());
        }

        validatePasswordStrength(rawPassword);
        user.setPassword(passwordEncoder.encode(rawPassword));

        // 4. 设置默认值
        if (user.getStatus() == null) {
            user.setStatus((byte) 1); // 默认启用
        }

        user.setCreateTime(LocalDateTime.now());
        user.setUpdateTime(LocalDateTime.now());

        // 5. 保存用户
        this.save(user);
        log.info("用户创建成功: ID={}, Username={}", user.getId(), user.getUsername());
        return user;
    }


    @Override
    public boolean updateUserWithValidation(SysUser user) {
        log.info("开始更新用户: ID={}", user.getId());
        // 1. 参数验证
        if (user.getId() == null) {
            throw new IllegalArgumentException("用户ID不能为空");
        }

        // 2. 检查用户是否存在
        SysUser existingUser = this.getById(user.getId());
        if (existingUser == null) {
            log.warn("更新用户失败: 用户不存在 - ID={}", user.getId());
            throw UserException.userNotFound();
        }

        // 3. 如果用户名被修改，检查新用户名是否已存在（只在首次执行，重试时无需重复校验）
        if (StringUtils.hasText(user.getUsername()) &&
                !existingUser.getUsername().equals(user.getUsername())) {
            if (isUsernameExists(user.getUsername())) {
                log.warn("更新用户失败: 用户名已存在 - {}", user.getUsername());
                throw UserException.usernameExists();
            }
        }

        // 使用重试机制处理乐观锁冲突
        return RetryHelper.retryOnOptimisticLock(() -> {
            SysUser latest = this.getById(user.getId());
            if (latest == null) {
                throw UserException.userNotFound();
            }

            // 只更新允许修改的业务字段
            latest.setUsername(user.getUsername());
            latest.setRealName(user.getRealName());
            latest.setRoleId(user.getRoleId());
            latest.setDepartment(user.getDepartment());
            latest.setUpdateTime(LocalDateTime.now());

            boolean success = this.updateById(latest);
            if (success) {
                log.info("用户更新成功: ID={}", user.getId());
            } else {
                log.error("用户更新失败: ID={}", user.getId());
                throw new OptimisticLockingFailureException("乐观锁冲突");
            }
            return success;
        }, 3);
    }

    @Override
    public boolean changePasswordWithValidation(Long userId, String oldPassword, String newPassword) {
        log.info("开始修改密码: ID={}", userId);
        // 1. 参数验证
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("用户ID无效");
        }

        if (!StringUtils.hasText(oldPassword) || !StringUtils.hasText(newPassword)) {
            throw new IllegalArgumentException("密码不能为空");
        }

        // 2. 获取用户
        SysUser user = this.getById(userId);
        if (user == null) {
            log.warn("修改密码失败: 用户不存在 - ID={}", userId);
            throw UserException.userNotFound();
        }

        // 3. 验证旧密码
        if (!passwordEncoder.matches(oldPassword, user.getPassword())) {
            log.warn("修改密码失败: 旧密码错误 - ID={}", userId);
            throw UserException.passwordIncorrect();
        }

        // 4. 验证新密码强度
        validatePasswordStrength(newPassword);

        // 5. 更新密码
        return RetryHelper.retryOnOptimisticLock(() -> {
            SysUser latest = this.getById(userId);
            if (latest == null) {
                throw UserException.userNotFound();
            }
            latest.setPassword(passwordEncoder.encode(newPassword));
            latest.setUpdateTime(LocalDateTime.now());
            boolean success = this.updateById(latest);
            if (success) {
                log.info("密码修改成功: ID={}", userId);
            } else {
                // ★ 抛出异常触发重试
                throw new OptimisticLockingFailureException("乐观锁冲突");
            }
            return success;
        }, 3);
    }

    @Override
    public boolean resetPasswordWithValidation(Long userId, String newPassword) {
        log.info("开始重置密码: ID={}", userId);
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("用户ID无效");
        }

        SysUser user = this.getById(userId);
        if (user == null) {
            log.warn("重置密码失败: 用户不存在 - ID={}", userId);
            throw UserException.userNotFound();
        }

        // 设置默认密码
        String password = StringUtils.hasText(newPassword) ? newPassword : "123456";
        validatePasswordStrength(password);

        return RetryHelper.retryOnOptimisticLock(() -> {
            SysUser latest = this.getById(userId);
            if (latest == null) {
                throw UserException.userNotFound();
            }
            latest.setPassword(passwordEncoder.encode(password));
            latest.setUpdateTime(LocalDateTime.now());
            boolean success = this.updateById(latest);
            if (success) {
                log.info("密码重置成功: ID={}", userId);
            } else {
                // ★ 抛出异常触发重试
                throw new OptimisticLockingFailureException("乐观锁冲突");
            }
            return success;
        }, 3);
    }

    @Override
    public boolean updateUserStatusWithValidation(Long userId, Byte status) {
        log.info("开始更新用户状态: ID={}, Status={}", userId, status);
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("用户ID无效");
        }

        if (status == null || (status != 0 && status != 1)) {
            throw new IllegalArgumentException("状态值无效（0-禁用，1-启用）");
        }

        SysUser user = this.getById(userId);
        if (user == null) {
            log.warn("更新状态失败: 用户不存在 - ID={}", userId);
            throw UserException.userNotFound();
        }

        return RetryHelper.retryOnOptimisticLock(() -> {
            SysUser latest = this.getById(userId);
            if (latest == null) {
                throw UserException.userNotFound();
            }
            latest.setStatus(status);
            latest.setUpdateTime(LocalDateTime.now());
            boolean success = this.updateById(latest);
            if (success) {
                log.info("用户状态更新成功: ID={}, Status={}", userId, status);
            } else {
                // ★ 抛出异常触发重试
                throw new OptimisticLockingFailureException("乐观锁冲突");
            }
            return success;
        }, 3);
    }

    @Override
    public SysUser authenticateWithValidation(String username, String password) {
        log.info("用户登录尝试: Username={}", username);
        if (!StringUtils.hasText(username) || !StringUtils.hasText(password)) {
            throw new IllegalArgumentException("用户名和密码不能为空");
        }

        SysUser user = getUserByUsername(username);
        if (user == null) {
            log.warn("登录失败: 用户不存在 - {}", username);
            throw UserException.userNotFound();
        }

        if (user.getStatus() == 0) {
            log.warn("登录失败: 用户已被禁用 - {}", username);
            throw UserException.userDisabled();
        }

        if (!passwordEncoder.matches(password, user.getPassword())) {
            log.warn("登录失败: 密码错误 - {}", username);
            throw UserException.passwordIncorrect();
        }

        // 更新最后登录时间
        user.setUpdateTime(LocalDateTime.now());
        try {
            this.updateById(user);
        } catch (OptimisticLockingFailureException e) {
            log.warn("更新最后登录时间失败（版本冲突），用户ID: {}", user.getId());
            // 登录成功但更新时间失败，不影响主流程
        }
        log.info("登录成功: ID={}, Username={}", user.getId(), username);
        return user;
    }

    // ========== 私有方法 ==========

    /**
     * 验证创建用户的参数
     */
    private void validateUserForCreate(SysUser user) {
        if (user == null) {
            throw new IllegalArgumentException("用户信息不能为空");
        }

        if (!StringUtils.hasText(user.getUsername())) {
            throw new IllegalArgumentException("用户名不能为空");
        }

        // 用户名格式验证（字母开头，允许字母数字下划线，长度3-20）
        if (!user.getUsername().matches("^[a-zA-Z][a-zA-Z0-9_]{2,19}$")) {
            throw new IllegalArgumentException("用户名格式错误：字母开头，允许字母数字下划线，长度3-20");
        }

        if (!StringUtils.hasText(user.getRealName())) {
            throw new IllegalArgumentException("真实姓名不能为空");
        }

        if (user.getRoleId() == null || user.getRoleId() <= 0) {
            throw new IllegalArgumentException("角色ID不能为空");
        }
        // 如果角色是医生（roleId=2），且科室为空，则抛出异常
        if (user.getRoleId() == 2 && (user.getDepartment() == null || user.getDepartment().trim().isEmpty())) {
            throw new IllegalArgumentException("医生必须填写科室");
        }
    }

    /**
     * 验证密码强度
     */
    private void validatePasswordStrength(String password) {
        if (!StringUtils.hasText(password)) {
            throw new IllegalArgumentException("密码不能为空");
        }

        // 密码长度要求
        if (password.length() < 6) {
            throw UserException.weakPassword();
        }

        // 简单的密码强度验证：至少包含字母和数字
        if (!password.matches("^(?=.*[a-zA-Z])(?=.*\\d).+$")) {
            throw new IllegalArgumentException("密码需包含字母和数字");
        }
    }
}