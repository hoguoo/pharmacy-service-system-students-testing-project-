package com.pharmacy.system.config;

import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
/**
 * MyBatis-Plus分页插件配置（仅补全基础配置，不改动你的业务逻辑/层级）
 * 没有此配置，分页查询会返回total=0/records=[]
 */
@Configuration // 标记为配置类，Spring启动时自动加载
public class MybatisPlusConfig {

    /**
     * 配置分页插件（适配MySQL，与你的数据库类型匹配）
     */
    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        // 乐观锁插件
        interceptor.addInnerInterceptor(new OptimisticLockerInnerInterceptor());
        // 添加分页拦截器，这是分页功能生效的核心
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor());
        return interceptor;
    }

}
