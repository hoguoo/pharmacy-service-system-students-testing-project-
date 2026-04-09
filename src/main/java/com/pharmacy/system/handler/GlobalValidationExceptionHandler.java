package com.pharmacy.system.handler; // 位置必须正确

import com.pharmacy.system.common.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 全局参数校验异常处理器（最高优先级，批量返回所有错误）
 */
@Slf4j // 日志注解，必须加
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE) // 最高优先级，避免被其他处理器覆盖
public class GlobalValidationExceptionHandler {

    // 专门处理@RequestBody + @Valid的参数校验失败（你要的核心场景）
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleMethodArgumentNotValid(MethodArgumentNotValidException e) {
        // 1. 获取所有校验错误（关键：现在能拿到全部了）
        List<FieldError> allErrors = e.getBindingResult().getFieldErrors();

        // 2. 打印日志（确认拿到所有错误，方便排查）
        log.error("【参数校验失败】共检测到 {} 个错误，详情：{}", allErrors.size(), allErrors);

        // 3. 拼接所有错误提示（用分号分隔）+ 修复空指针（唯一新增的关键修复）
        String errorMsg = allErrors.stream()
                .map(error -> {
                    // 新增：防止getDefaultMessage()返回null导致空指针
                    String msg = Objects.requireNonNullElse(error.getDefaultMessage(), "参数格式错误");
                    return error.getField() + ": " + msg;
                })
                .collect(Collectors.joining("；"));

        // 4. 打印拼接后的提示日志
        log.error("【参数校验失败】最终返回提示：{}", errorMsg);

        // 5. 返回错误（你的Result.fail只传msg，完全保留）
        return Result.fail(errorMsg);
    }
}
