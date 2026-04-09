package com.pharmacy.system;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.EnableAsync;
/**
 * 主启动类（保留完整层级必备，贴合大纲）
 */
@SpringBootApplication

@MapperScan("com.pharmacy.system.mapper") // 扫描生成器生成的Mapper包，无兼容错误
@EnableScheduling
public class PharmacySystemApplication {

    public static void main(String[] args) {
        SpringApplication.run(PharmacySystemApplication.class, args);
    }

}
