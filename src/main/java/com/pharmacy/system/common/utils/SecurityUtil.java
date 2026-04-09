package com.pharmacy.system.common.utils;

import com.pharmacy.system.entity.SysUser;
import com.pharmacy.system.security.JwtAuthenticationFilter;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;

@Component
public class SecurityUtil {

    /**
     * 获取当前认证的用户ID
     */
    private static final Logger log = LoggerFactory.getLogger(SecurityUtil.class);

    public static Long getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null) {
            log.debug("Authentication details class: {}", authentication.getDetails().getClass().getName());
            Object details = authentication.getDetails();
            if (details instanceof Map) {
                Map<?, ?> map = (Map<?, ?>) details;
                Object userIdObj = map.get("userId");
                log.debug("userIdObj from details map: {}", userIdObj);
                if (userIdObj instanceof Long) {
                    return (Long) userIdObj;
                } else if (userIdObj instanceof Integer) {
                    return ((Integer) userIdObj).longValue();
                } else if (userIdObj instanceof String) {
                    try {
                        return Long.parseLong((String) userIdObj);
                    } catch (NumberFormatException e) {
                        return null;
                    }
                }
            }
        }
        return null;
    }


    /**
     * 获取当前用户名
     */

    public static String getCurrentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null) {
            log.debug("尝试获取用户名，Authentication 对象: {}", authentication);

            // 1. 首先尝试从 details 中获取
            Object details = authentication.getDetails();
            if (details instanceof Map) {
                Map<?, ?> map = (Map<?, ?>) details;
                Object usernameObj = map.get("username");
                if (usernameObj != null) {
                    log.debug("从 details map 中获取到用户名: {}", usernameObj);
                    return usernameObj.toString();
                }
            }

            // 2. 从 principal 中获取
            Object principal = authentication.getPrincipal();
            log.debug("Principal 类型: {}", principal != null ? principal.getClass().getName() : "null");

            if (principal instanceof Map) {
                Map<?, ?> principalMap = (Map<?, ?>) principal;
                Object usernameObj = principalMap.get("username");
                if (usernameObj != null) {
                    log.debug("从 principal map 中获取到用户名: {}", usernameObj);
                    return usernameObj.toString();
                }

                // 有些 JWT 实现使用 sub 字段存储用户名
                Object subObj = principalMap.get("sub");
                if (subObj != null) {
                    log.debug("从 principal map 中获取到 sub: {}", subObj);
                    return subObj.toString();
                }
            }

            // 3. 如果是 UserDetails 类型
            if (principal instanceof UserDetails) {
                String username = ((UserDetails) principal).getUsername();
                log.debug("从 UserDetails 中获取到用户名: {}", username);
                return username;
            }

            // 4. 如果是 String 类型（JWT subject）
            if (principal instanceof String) {
                log.debug("Principal 是 String 类型: {}", principal);
                // 检查是否是 anonymousUser
                if (!"anonymousUser".equals(principal)) {
                    return (String) principal;
                }
            }

            // 5. 如果是 SysUser 类型
            if (principal instanceof SysUser) {
                String username = ((SysUser) principal).getUsername();
                log.debug("从 SysUser 中获取到用户名: {}", username);
                return username;
            }

            // 6. 最后尝试 authentication.getName()
            String name = authentication.getName();
            log.debug("从 authentication.getName() 获取到: {}", name);
            if (name != null && !"anonymousUser".equals(name)) {
                return name;
            }
        }

        log.warn("无法获取当前用户名，返回 null");
        return null;
    }

    /**
     * 获取当前用户详细信息
     */
    public static JwtAuthenticationFilter.UserDetails getCurrentUserDetails() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null) {
            Object details = authentication.getDetails();
            if (details instanceof JwtAuthenticationFilter.UserDetails) {
                return (JwtAuthenticationFilter.UserDetails) details;
            }
        }
        return null;
    }

}