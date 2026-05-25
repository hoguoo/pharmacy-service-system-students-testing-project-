package com.pharmacy.system.common.utils;

import com.pharmacy.system.common.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;

import java.io.Serializable;
import java.util.function.Function;
import java.util.function.Supplier;
@Slf4j
@Component
public class RetryHelper {

    /**
     * 简单的乐观锁重试（不带实体重载）
     * 适用于 action 内部已经自行处理了最新数据读取的场景。
     *
     * @param action     业务操作，返回 true 表示成功
     * @param maxRetries 最大重试次数（总执行次数 = maxRetries + 1）
     * @return 操作是否成功
     * @throws OptimisticLockingFailureException 重试耗尽后抛出
     */
    public static boolean retryOnOptimisticLock(Supplier<Boolean> action, int maxRetries) {
        int attempts = 0;
        while (attempts <= maxRetries) {
            try {
                return action.get();
            } catch (OptimisticLockingFailureException e) {
                attempts++;
                log.warn("乐观锁冲突，第{}次重试", attempts);
                if (attempts > maxRetries) {
                    throw e; // 重试耗尽，抛出原始异常
                }
                // 指数退避，避免活锁
                try {
                    Thread.sleep((long) Math.pow(2, attempts) * 10);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException("重试被中断", ie);
                }
            }
        }
        return false; // 理论上不会执行到这里
    }

    /**
     * 带实体重新加载的乐观锁重试（推荐）
     * 每次重试都会通过 reloadFunc 重新从数据库加载最新实体，然后再执行更新逻辑。
     *
     * @param id          实体主键ID
     * @param reloadFunc  重新加载实体的函数，通常传入 service::getById
     * @param updateLogic 对最新实体设置字段并执行 updateById 的逻辑，返回 true 表示更新成功
     * @param maxRetries  最大重试次数
     * @param <T>         实体类型
     * @throws OptimisticLockingFailureException 重试耗尽后抛出
     * @throws BusinessException                数据不存在时抛出
     */
    public static <T> void retryOnOptimisticLockWithReload(
            Serializable id,
            Function<Serializable, T> reloadFunc,
            Function<T, Boolean> updateLogic,
            int maxRetries) {

        int attempts = 0;
        while (true) {
            try {
                T latest = reloadFunc.apply(id);
                if (latest == null) {
                    throw new BusinessException("数据不存在或已被删除");
                }
                boolean success = updateLogic.apply(latest);
                if (!success) {
                    // updateById 返回 false 视为乐观锁失败（通常是因为版本号不匹配）
                    throw new OptimisticLockingFailureException("数据已被其他事务修改，更新失败");
                }
                return; // 成功，退出
            } catch (OptimisticLockingFailureException e) {
                attempts++;
                if (attempts > maxRetries) {
                    throw e; // 重试耗尽
                }
                try {
                    Thread.sleep((long) Math.pow(2, attempts) * 10);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException("重试被中断", ie);
                }
            }
        }
    }
}