package com.pharmacy.system.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 异常处理配置
 * 绑定 application.properties 中的 pharmacy.exception.* 属性
 */
@Data
@Component
@ConfigurationProperties(prefix = "pharmacy.exception")
public class ExceptionProperties {

    /**
     * 是否显示详细错误信息
     * 默认值: false (生产环境)
     */
    private boolean showDetail = false;

    /**
     * 异常日志级别
     * 可选值: error, warn, info, debug
     * 默认值: warn
     */
    private String logLevel = "warn";
}