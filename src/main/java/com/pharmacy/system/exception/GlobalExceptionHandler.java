package com.pharmacy.system.exception;

import com.pharmacy.system.common.BusinessException;
import com.pharmacy.system.common.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;


import java.util.List;
import java.util.stream.Collectors;
/**
 * 全局异常处理器：统一处理参数校验异常、通用异常，返回Result格式
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * 处理@NotNull等控制器参数校验异常（ConstraintViolationException）
     * 例如：@NotNull(message = "药品ID不能为空") 在Controller方法参数上
     */
    @ExceptionHandler(jakarta.validation.ConstraintViolationException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleConstraintViolationException(jakarta.validation.ConstraintViolationException e) {
        // 获取第一个错误提示（使用e）
        String errorMsg = e.getConstraintViolations().iterator().next().getMessage();
        log.warn("【参数校验异常】约束违反: {}", errorMsg);
        return Result.fail(errorMsg);
    }

    /**
     * 处理缺失请求参数异常
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleMissingServletRequestParameterException(MissingServletRequestParameterException e) {
        String errorMsg = "参数缺失：" + e.getParameterName() + "（" + e.getMessage() + "）";
        log.warn("【参数缺失异常】{}", errorMsg);
        return Result.fail(errorMsg);
    }

    /**
     * 处理参数类型不匹配异常
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleMethodArgumentTypeMismatchException(MethodArgumentTypeMismatchException e) {
        String requiredType = e.getRequiredType() != null ? e.getRequiredType().getSimpleName() : "正确类型";
        String errorMsg = String.format("参数类型错误：参数'%s'需传入%s（实际传入：%s）",
                e.getName(), requiredType, e.getValue());
        log.warn("【参数类型异常】{}", errorMsg);
        return Result.fail(errorMsg);
    }

    /**
     * 处理请求体不可读异常（JSON解析错误）
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleHttpMessageNotReadableException(HttpMessageNotReadableException e) {
        // 开发阶段保留原始异常信息，方便排查问题（使用e）
        String originalMsg = e.getMessage();
        String errorMsg = "请求参数格式错误：请检查JSON语法、特殊字符或重复字段";

        log.error("【请求体解析异常】原始错误: {}", originalMsg);
        return Result.fail(errorMsg);
    }

    /**
     * 处理业务异常
     */
    @ExceptionHandler(BusinessException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleBusinessException(BusinessException e) {
        // 使用e的code和message
        String errorMsg = e.getMessage();
        log.warn("【业务异常】错误码: {}, 消息: {}", e.getCode(), errorMsg);
        return Result.fail(errorMsg);
    }

    /**
     * 处理通用异常（比如空指针、数据库异常等）
     * 注意：这个会被更具体的异常处理器覆盖（如DuplicateKeyException等）
     * 但作为兜底处理器保留
     */


    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleMethodArgumentNotValid(MethodArgumentNotValidException e) {
        List<FieldError> errors = e.getBindingResult().getFieldErrors();
        String errorMsg = errors.stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining("；"));

        log.warn("【参数校验失败】{}", errorMsg);
        return Result.fail(errorMsg);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleIllegalArgumentException(IllegalArgumentException e) {
        log.warn("【非法参数异常】{}", e.getMessage());
        return Result.fail(e.getMessage());
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public Result<Void> handleException(Exception e) {
        log.error("【系统异常】", e);
        return Result.error("系统异常，请稍后重试");
    }
}