package com.pharmacy.system.security;

import com.pharmacy.system.entity.SysUser;
import com.pharmacy.system.service.SysUserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
@Slf4j
@Service
@RequiredArgsConstructor
public class SecurityUserDetailsService implements UserDetailsService {

    private final SysUserService sysUserService;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        log.info("正在加载用户: {}", username);
        SysUser user = sysUserService.getUserByUsername(username);

        if (user == null) {
            throw new UsernameNotFoundException("用户不存在: " + username);
        }

        if (user.getStatus() != 1) {
            throw new UsernameNotFoundException("用户已被禁用: " + username);
        }
        log.info("找到用户: ID={}, Username={}, RoleId={}",
                user.getId(), user.getUsername(), user.getRoleId());

        String roleName = getRoleName(user.getRoleId());
        log.info("用户角色转换为: {}", roleName);
        return User.builder()
                .username(user.getUsername())
                .password(user.getPassword())
                .disabled(user.getStatus() == 0)
                .accountExpired(false)
                .accountLocked(false)
                .credentialsExpired(false)
                .roles(roleName)
                .build();
    }

    private String getRoleName(Long roleId) {
        if (roleId == 1) return "ADMIN";
        if (roleId == 2) return "DOCTOR";
        if (roleId == 3) return "PHARMACIST";
        return "USER";
    }
}