package com.pharmacy.system.generator;

import com.baomidou.mybatisplus.generator.FastAutoGenerator;
import com.baomidou.mybatisplus.generator.config.OutputFile;
import com.baomidou.mybatisplus.generator.engine.FreemarkerTemplateEngine;

import java.util.Collections;

public class CodeGenerator {

    public static void main(String[] args) {
        // 1. 已替换为你的实际信息
        String mysqlPassword = "123456"; // 你的MySQL root密码
        String authorName = "lazhu";    // 你的名字/昵称

        // 2. 数据库连接信息（不用改）
        String url = "jdbc:mysql://localhost:3306/pharmacy_dev?useSSL=false&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true";
        String username = "root"; // 你的MySQL用户名是root，这里已经默认填好

        // 3. 生成代码（直接运行即可）
        FastAutoGenerator.create(url, username, mysqlPassword)
                .globalConfig(builder -> builder.author(authorName)
                        .outputDir(System.getProperty("user.dir") + "/src/main/java")
                        .commentDate("yyyy-MM-dd")
                        .disableOpenDir())
                .packageConfig(builder -> builder.parent("com.pharmacy.system")
                        .entity("entity")
                        .mapper("mapper")
                        .service("com/pharmacy/system/service")
                        .serviceImpl("service.impl")
                        .controller("controller")
                        .pathInfo(Collections.singletonMap(OutputFile.xml,
                                System.getProperty("user.dir") + "/src/main/resources/mapper")))
                .strategyConfig(builder -> builder.addInclude("drug", "sys_user", "drug_batch")
                        .entityBuilder()
                        .enableLombok()
                        .enableTableFieldAnnotation()
                        .controllerBuilder()
                        .enableRestStyle()
                        .serviceBuilder()
                        .formatServiceFileName("%sService"))
                .templateEngine(new FreemarkerTemplateEngine())
                .execute();

        System.out.println("代码生成完成！");
    }
}
