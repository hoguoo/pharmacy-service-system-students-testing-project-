package com.pharmacy.system.common;

/**
 * 用户模块异常
 */
public class UserException extends BusinessException {

    // 预定义的错误码
    public static final int USER_NOT_FOUND = 1001;
    public static final int USERNAME_EXISTS = 1002;
    public static final int PASSWORD_INCORRECT = 1003;
    public static final int USER_DISABLED = 1004;
    public static final int WEAK_PASSWORD = 1005;
    public static final int INVALID_ROLE = 1006;

    public UserException(String message) {
        super(message);
    }

    public UserException(Integer code, String message) {
        super(code, message);
    }

    public static UserException usernameExists() {
        return new UserException(USERNAME_EXISTS, "用户名已存在");
    }

    public static UserException userNotFound() {
        return new UserException(USER_NOT_FOUND, "用户不存在");
    }

    public static UserException passwordIncorrect() {
        return new UserException(PASSWORD_INCORRECT, "密码错误");
    }

    public static UserException userDisabled() {
        return new UserException(USER_DISABLED, "用户已被禁用");
    }

    public static UserException invalidRole() {
        return new UserException(INVALID_ROLE, "无效的角色");
    }

    public static UserException weakPassword() {
        return new UserException(WEAK_PASSWORD, "密码强度不足，至少6位且包含字母和数字");
    }
}