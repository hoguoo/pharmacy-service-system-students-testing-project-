package com.pharmacy.system.common;

import lombok.Data;
import lombok.EqualsAndHashCode;
/**
 * 严格按大纲要求：保留完整构造函数和get/set，不简化
 */
@Data
@EqualsAndHashCode(callSuper = false)
public class BusinessException extends RuntimeException {
    private Integer code;

    public BusinessException(String message) {
        super(message);
        this.code = Result.FAIL_CODE;
    }

    public BusinessException(Integer code, String message) {
        super(message);
        this.code = code;
    }

    public BusinessException(Integer code, String message, Object data) {
        super(message);
        this.code = code;

    }

}

