package com.pharmacy.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.pharmacy.system.entity.Drug;
import com.pharmacy.system.entity.DrugBatch;
import com.pharmacy.system.mapper.DrugBatchMapper;
import com.pharmacy.system.mapper.DrugMapper;
import com.pharmacy.system.mapper.WarehouseDrugStockMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.concurrent.CompletableFuture;

@Component
@Slf4j
public class WarningAsyncService {

    @Autowired
    private DrugMapper drugMapper;
    @Autowired
    private DrugWarningService drugWarningService;
    @Autowired
    private WarehouseDrugStockMapper warehouseDrugStockMapper;
    @Autowired
    private DrugBatchMapper drugBatchMapper;
    @Autowired
    private  WarningAsyncInnerService innerService; // 注入独立事务 Bean
    @Autowired
    private  ThreadPoolTaskExecutor warningTaskExecutor;
    public void triggerAsyncForTransfer(Long drugId,
                                        Integer oldTotalStock, Integer newTotalStock,
                                        Long sourceWarehouseId, Integer oldSourceStock,
                                        Long targetWarehouseId, Integer oldTargetStock) {
        CompletableFuture.runAsync(() -> {
            innerService.executeWarningForTransfer(drugId, oldTotalStock, newTotalStock,
                    sourceWarehouseId, oldSourceStock, targetWarehouseId, oldTargetStock);
        }, warningTaskExecutor).exceptionally(e -> {
            log.error("异步预警任务异常(调配), drugId={}", drugId, e);
            return null;
        });
    }
    /**
     * 通过线程池异步触发预警（内部调用独立事务服务）
     */
    public void triggerAsync(Long drugId, Integer oldTotalStock, Integer newTotalStock,
                             Long warehouseId, Integer oldWarehouseStock) {
        CompletableFuture.runAsync(() -> {
            innerService.executeWarningInNewTx(drugId, oldTotalStock, newTotalStock,
                    warehouseId, oldWarehouseStock);
        }, warningTaskExecutor).exceptionally(e -> {
            log.error("异步预警任务异常, drugId={}", drugId, e);
            return null;
        });
    }
    @Async("warningTaskExecutor")
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void executeBatchAndInventoryWarning(Long drugId, Integer oldStock, Integer newStock, Long warehouseId) {
        try {
            Drug drug = drugMapper.selectById(drugId);
            if (drug == null || drug.getIsDeleted() == 1 || drug.getStatus() == 0) return;

            // 药品总库存预警
            drugWarningService.checkInventoryWarning(drug, oldStock, newStock);
            // 批次过期预警
            drugWarningService.checkBatchExpiryWarning(drugId);
            // 数据一致性预警
            drugWarningService.checkAndCreateConsistencyWarning(drugId);

            // 仓库级低库存预警（如果需要仓库ID）
            if (warehouseId != null) {
                // 计算该仓库该药品的批次总库存
                List<DrugBatch> batches = drugBatchMapper.selectList(
                        new LambdaQueryWrapper<DrugBatch>()
                                .eq(DrugBatch::getDrugId, drugId)
                                .eq(DrugBatch::getWarehouseId, warehouseId)
                                .eq(DrugBatch::getIsDeleted, 0)
                );
                int warehouseTotalStock = batches.stream().mapToInt(DrugBatch::getStockQuantity).sum();
                drugWarningService.checkWarehouseLowStock(drug, warehouseId, warehouseTotalStock, warehouseTotalStock);
            }
        } catch (Exception e) {
            log.error("异步预警执行失败, drugId={}", drugId, e);
        }
    }
}