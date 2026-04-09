package com.pharmacy.system.exception;

import com.pharmacy.system.common.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.sql.SQLException;

/**
 * 数据库异常处理器
 * 专门处理数据库相关的异常
 */
@Slf4j
@RestControllerAdvice
@Order(1) // 在GlobalExceptionHandler之前执行
public class DatabaseExceptionHandler {

    /**
     * 处理唯一约束异常（如重复药品编码）
     */
    @ExceptionHandler(DuplicateKeyException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Result<Void> handleDuplicateKeyException(DuplicateKeyException e) {
        String message = e.getMessage();
        String errorMsg = "数据已存在，请检查唯一性约束";

        // 根据错误消息判断具体是哪个字段重复
        if (message != null) {
            if (message.contains("drug_code")) {
                errorMsg = "药品编码已存在，请更换编码";
            } else if (message.contains("username")) {
                errorMsg = "用户名已存在，请更换用户名";
            } else if (message.contains("phone")) {
                errorMsg = "手机号已注册，请更换手机号";
            } else if (message.contains("email")) {
                errorMsg = "邮箱已注册，请更换邮箱";
            }
        }

        log.error("【数据重复异常】{}", errorMsg);
        // 返回409冲突错误，使用Result.fail（code=400）但状态码为409
        // 注意：Result.fail固定返回code=400，但HTTP状态码是409
        return Result.fail(errorMsg);
    }

    /**
     * 处理数据完整性异常
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleDataIntegrityViolationException(DataIntegrityViolationException e) {
        String message = e.getMessage();
        String errorMsg = "数据完整性校验失败";

        if (message != null) {
            if (message.contains("doesn't have a default value")) {
                errorMsg = "缺少必填字段，请检查数据完整性";
            } else if (message.contains("foreign key constraint fails")) {
                errorMsg = "关联数据不存在，请检查外键约束";
            } else if (message.contains("Data truncation")) {
                errorMsg = "数据过长，超出字段限制";
            }
        }

        log.error("【数据完整性异常】{}", errorMsg, e);
        return Result.fail(errorMsg);
    }

    /**
     * 处理数据访问异常
     */
    @ExceptionHandler(DataAccessException.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public Result<Void> handleDataAccessException(DataAccessException e) {
        log.error("【数据访问异常】", e);
        return Result.error("数据访问异常，请检查数据库连接或SQL语句");
    }

    /**
     * 处理SQL语法异常
     */
    @ExceptionHandler(BadSqlGrammarException.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public Result<Void> handleBadSqlGrammarException(BadSqlGrammarException e) {
        log.error("【SQL语法异常】", e);
        return Result.error("SQL语法错误，请联系管理员");
    }

    /**
     * 处理SQL异常
     */
    @ExceptionHandler(SQLException.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public Result<Void> handleSQLException(SQLException e) {
        log.error("【SQL执行异常】错误码: {}, 错误信息: {}", e.getErrorCode(), e.getMessage(), e);
        return Result.error("数据库操作异常，请稍后重试");
    }
}