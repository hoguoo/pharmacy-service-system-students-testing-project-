// src/main/java/com/pharmacy/system/exception/PrescriptionExceptionHandler.java
package com.pharmacy.system.exception;

import com.pharmacy.system.exception.PrescriptionException;
import com.pharmacy.system.common.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Slf4j
@RestControllerAdvice
@Order(3) // 优先级高于GlobalExceptionHandler
public class PrescriptionExceptionHandler {

    @ExceptionHandler(PrescriptionException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handlePrescriptionException(PrescriptionException e) {
        log.warn("处方业务异常: code={}, message={}", e.getCode(), e.getMessage());
        return Result.error(e.getCode(), e.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleIllegalArgumentException(IllegalArgumentException e) {
        log.warn("参数异常: {}", e.getMessage());
        return Result.error(400, e.getMessage());
    }

    @ExceptionHandler(IllegalStateException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleIllegalStateException(IllegalStateException e) {
        log.warn("状态异常: {}", e.getMessage());
        return Result.error(400, e.getMessage());
    }
}