package com.pharmacy.system.config; // 必须和你的项目包名一致

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.hibernate.validator.HibernateValidator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 校验器配置：关闭快速失败，让校验器检查所有错误（而非只第一个）
 */
@Configuration // 标记为配置类，Spring启动时会加载
public class ValidatorConfig {

    @Bean
    public Validator validator() {
        // 核心修复：使用try-with-resources自动关闭ValidatorFactory，避免资源泄漏
        try (ValidatorFactory factory = Validation.byProvider(HibernateValidator.class)
                .configure()
                .failFast(false) // 保留原有逻辑：检查所有错误
                .buildValidatorFactory()) {
            // 从工厂获取Validator实例（工厂会在try块结束后自动close）
            return factory.getValidator();
        }
    }
}
