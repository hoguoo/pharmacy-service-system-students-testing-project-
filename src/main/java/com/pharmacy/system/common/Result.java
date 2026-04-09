package com.pharmacy.system.common; // 包名必须和你的项目结构一致

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 统一接口返回格式类
 * 解决所有接口返回格式混乱的问题，Controller中直接用Result.success()/Result.fail()
 */
@Data
@NoArgsConstructor // 无参构造器（Lombok自动生成）
@AllArgsConstructor // 全参构造器（Lombok自动生成）
public class Result<T> {
    // 状态码：200=成功，400=参数错误，500=服务器错误
    private Integer code;
    // 提示信息
    private String msg;
    // 返回数据（泛型，适配任意数据类型）
    private T data;

    // 成功状态码常量
    public static final int SUCCESS_CODE = 200;
    public static final int FAIL_CODE = 400;
    public static final int ERROR_CODE = 500;

    // HTTP状态码对应
    public static final int UNAUTHORIZED_CODE = 401;
    public static final int FORBIDDEN_CODE = 403;
    public static final int NOT_FOUND_CODE = 404;
    public static final int CONFLICT_CODE = 409;

    // 成功方法
    public static <T> Result<T> success() {
        return new Result<>(SUCCESS_CODE, "操作成功", null);
    }

    public static <T> Result<T> success(T data) {
        return new Result<>(SUCCESS_CODE, "操作成功", data);
    }

    public static <T> Result<T> success(String message, T data) {
        return new Result<>(SUCCESS_CODE, message, data);
    }

    // 失败方法
    public static <T> Result<T> fail(String msg) {
        return new Result<>(FAIL_CODE, msg, null);
    }

    public static <T> Result<T> fail(Integer code, String msg) {
        return new Result<>(code, msg, null);
    }

    // 错误方法
    public static <T> Result<T> error(String msg) {
        return new Result<>(ERROR_CODE, msg, null);
    }

    public static <T> Result<T> error(Integer code, String msg) {
        return new Result<>(code, msg, null);
    }
    // 在Result.java中添加这个方法：
// 在Result类中添加这2个方法：


}
