package com.pharmacy.system.config;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.pharmacy.system.common.utils.SecurityUtil;
import com.pharmacy.system.entity.DrugChangeLog;
import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;

import org.springframework.web.bind.annotation.*;



import java.util.*;
import java.time.LocalDateTime;
@Slf4j
@Component
public class MyMetaObjectHandler implements MetaObjectHandler {


    @Override
    public void insertFill(MetaObject metaObject) {
        log.info("=== MyMetaObjectHandler.insertFill 开始 ===");
        log.info("实体类: {}", metaObject.getOriginalObject().getClass().getSimpleName());

        Long currentUserId = SecurityUtil.getCurrentUserId();
        String currentUsername = SecurityUtil.getCurrentUsername();
        LocalDateTime now = LocalDateTime.now();

        log.info("当前用户ID: {}, 用户名: {}", currentUserId, currentUsername);
        // DrugChangeLog 表的特殊处理
        if (metaObject.getOriginalObject() instanceof DrugChangeLog) {
            log.info("处理 DrugChangeLog 插入");
            // 设置操作人ID
            if (currentUserId != null) {
                this.setFieldValByName("operatorId", currentUserId, metaObject);
            }
            // 设置操作人姓名
            if (currentUsername != null) {
                this.setFieldValByName("operatorName", currentUsername, metaObject);
            }
            // 设置操作时间
            this.setFieldValByName("operationTime", now, metaObject);

            return;
        }
        // 设置创建时间（支持多种字段名）
        this.fillStrategy(metaObject, "createTime", now);  // DrugBatch 字段
        this.fillStrategy(metaObject, "create_time", now); // 下划线格式
        this.fillStrategy(metaObject, "createdTime", now);

        // 设置更新时间（支持多种字段名）
        this.fillStrategy(metaObject, "updateTime", now);  // Drug 字段
        this.fillStrategy(metaObject, "updatedTime", now); // DrugBatch 字段
        this.fillStrategy(metaObject, "update_time", now); // 下划线格式
        this.fillStrategy(metaObject, "updated_time", now);

        // 设置创建者
        String creator = getCreator(currentUserId, currentUsername);
        this.fillStrategy(metaObject, "createdBy", creator);
        this.fillStrategy(metaObject, "created_by", creator);
        //设置状态和版本号
        this.setFieldValByName("isDeleted", 0, metaObject);
        this.setFieldValByName("version", 1, metaObject);
        //设置操作时间
        this.strictInsertFill(metaObject, "operationTime", LocalDateTime.class, LocalDateTime.now());
        // 设置更新者
        String updater = getCreator(currentUserId, currentUsername);
        this.fillStrategy(metaObject, "updatedBy", updater);
        this.fillStrategy(metaObject, "updated_by", updater);
        this.fillStrategy(metaObject, "operatorId", currentUserId);
        this.fillStrategy(metaObject, "operator_name", currentUsername);
        this.strictInsertFill(metaObject, "operator_id", Long.class, currentUserId);
        // 设置逻辑删除默认值
        this.fillStrategy(metaObject, "operatorName", currentUsername);
        log.info("=== MyMetaObjectHandler.insertFill 结束 ===");
    }

    @Override
    public void updateFill(MetaObject metaObject) {
        log.info("=== MyMetaObjectHandler.updateFill 开始 ===");
        log.info("实体类: {}", metaObject.getOriginalObject().getClass().getSimpleName());

        Long currentUserId = SecurityUtil.getCurrentUserId();
        String currentUsername = SecurityUtil.getCurrentUsername();
        LocalDateTime now = LocalDateTime.now();

        log.info("当前用户ID: {}, 用户名: {}", currentUserId, currentUsername);

        // 设置更新时间（支持多种字段名）
        this.fillStrategy(metaObject, "updateTime", now);  // Drug 字段
        this.fillStrategy(metaObject, "updatedTime", now); // DrugBatch 字段
        this.fillStrategy(metaObject, "update_time", now); // 下划线格式
        this.fillStrategy(metaObject, "updated_time", now);

        // 设置更新者
        String updater = getCreator(currentUserId, currentUsername);
        this.fillStrategy(metaObject, "updatedBy", updater);
        this.fillStrategy(metaObject, "updated_by", updater);
        this.fillStrategy(metaObject, "operatorId", currentUserId);
        this.fillStrategy(metaObject, "operator_name", currentUsername);

        log.info("=== MyMetaObjectHandler.updateFill 结束 ===");
    }

    private String getCreator(Long currentUserId, String currentUsername) {
        if (currentUserId != null) {
            return String.valueOf(currentUserId);
        } else if (currentUsername != null) {
            return currentUsername;
        } else {
            return "system";
        }
    }

}