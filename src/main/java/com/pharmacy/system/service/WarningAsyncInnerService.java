package com.pharmacy.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.pharmacy.system.entity.Drug;
import com.pharmacy.system.entity.DrugBatch;
import com.pharmacy.system.mapper.DrugBatchMapper;
import com.pharmacy.system.mapper.DrugMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class WarningAsyncInnerService {

    private final DrugMapper drugMapper;
    private final DrugWarningService drugWarningService;
    private final DrugBatchMapper drugBatchMapper;

    /**
     * 在独立事务中执行所有预警检查
     * oldTotalStock / oldWarehouseStock 由主事务传入（操作前准确值）
     * newStock 需在此方法内重新查询（确保读取到已提交的最新数据）
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void executeWarningInNewTx(Long drugId,
                                      Integer oldTotalStock, Integer newTotalStock,
                                      Long warehouseId,
                                      Integer oldWarehouseStock) {
        try {
            Drug drug = drugMapper.selectById(drugId);
            if (drug == null || drug.getIsDeleted() == 1 || drug.getStatus() == 0) return;

            // 1. 药品总库存预警
            drugWarningService.checkInventoryWarning(drug, oldTotalStock, newTotalStock);

            // 2. 批次过期预警
            drugWarningService.checkBatchExpiryWarning(drugId);

            // 3. 数据一致性检查
            drugWarningService.checkAndCreateConsistencyWarning(drugId);

            // 4. 仓库级低库存预警
            if (warehouseId != null) {
                // 重新查询最新仓库批次总库存（主事务已提交，可读到正确值）
                List<DrugBatch> batches = drugBatchMapper.selectList(
                        new LambdaQueryWrapper<DrugBatch>()
                                .eq(DrugBatch::getDrugId, drugId)
                                .eq(DrugBatch::getWarehouseId, warehouseId)
                                .eq(DrugBatch::getIsDeleted, 0)
                );
                int newWarehouseStock = batches.stream()
                        .mapToInt(DrugBatch::getStockQuantity).sum();

                // 传入准确的操作前仓库库存（由主事务传入）
                drugWarningService.checkWarehouseLowStock(
                        drug, warehouseId, oldWarehouseStock, newWarehouseStock);
            }
        } catch (Exception e) {
            log.error("异步预警执行失败, drugId={}", drugId, e);
        }
    }
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void executeWarningForTransfer(Long drugId, Integer oldTotalStock, Integer newTotalStock,
                                          Long sourceWarehouseId, Integer oldSourceStock,
                                          Long targetWarehouseId, Integer oldTargetStock) {
        Drug drug = drugMapper.selectById(drugId);
        if (drug == null || drug.getIsDeleted() == 1 || drug.getStatus() == 0) return;

        // 药品总库存预警
        drugWarningService.checkInventoryWarning(drug, oldTotalStock, newTotalStock);
        // 批次过期预警
        drugWarningService.checkBatchExpiryWarning(drugId);
        // 数据一致性预警
        drugWarningService.checkAndCreateConsistencyWarning(drugId);

        // 源仓库预警
        if (sourceWarehouseId != null) {
            int newSourceStock = drugBatchMapper.selectList(
                    new LambdaQueryWrapper<DrugBatch>()
                            .eq(DrugBatch::getDrugId, drugId)
                            .eq(DrugBatch::getWarehouseId, sourceWarehouseId)
                            .eq(DrugBatch::getIsDeleted, 0)
                            .eq(DrugBatch::getStatus, 1)
            ).stream().mapToInt(DrugBatch::getStockQuantity).sum();
            drugWarningService.checkWarehouseLowStock(drug, sourceWarehouseId, oldSourceStock, newSourceStock);
        }

        // 目标仓库预警
        if (targetWarehouseId != null) {
            int newTargetStock = drugBatchMapper.selectList(
                    new LambdaQueryWrapper<DrugBatch>()
                            .eq(DrugBatch::getDrugId, drugId)
                            .eq(DrugBatch::getWarehouseId, targetWarehouseId)
                            .eq(DrugBatch::getIsDeleted, 0)
                            .eq(DrugBatch::getStatus, 1)
            ).stream().mapToInt(DrugBatch::getStockQuantity).sum();
            drugWarningService.checkWarehouseLowStock(drug, targetWarehouseId, oldTargetStock, newTargetStock);
        }
    }
}