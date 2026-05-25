package com.pharmacy.system.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pharmacy.system.entity.DrugBatch;
import com.pharmacy.system.entity.dto.DrugBatchDTO;
import com.pharmacy.system.entity.query.DrugBatchQuery;
import com.pharmacy.system.entity.request.BatchCreateRequest;
import com.pharmacy.system.entity.request.BatchUpdateRequest;
import com.baomidou.mybatisplus.extension.service.IService;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

public interface DrugBatchService extends IService<DrugBatch> {

    DrugBatch createBatch(BatchCreateRequest request);
    boolean updateBatch(Long batchId, BatchUpdateRequest request);
    boolean deleteBatch(Long batchId);
    DrugBatchDTO getBatchById(Long batchId);
    IPage<DrugBatchDTO> pageQuery(DrugBatchQuery query);
    DrugBatchDTO selectAvailableBatchForDrug(Long drugId, Long warehouseId, Integer requiredQuantity);
    // 改为返回DTO列表
    List<DrugBatchDTO> listByDrugId(Long drugId);  // 修改这里

    List<DrugBatchDTO> listExpiringBatches(int warningDays);
    List<DrugBatchDTO> listExpiredBatches();
    List<DrugBatchDTO> listLowStockBatches();

    boolean isBatchNumberExists(String batchNumber);
    boolean updateBatchStock(Long batchId, Integer quantityChange,String prescriptionNo,String TransferNo,String reason);
    DrugBatchDTO getBatchStock(Long batchId);
    boolean batchOutStock(Long batchId, Integer outQuantity, String prescriptionNo);
    boolean batchDamage(Long batchId, Integer damageQuantity, String reason);
    List<String> generateBatchTraceCodes(Long batchId);
    Map<String, Object> getBatchTraceInfoByTraceCode(String traceCode);
    void recordInventoryMovement(DrugBatch batch, String movementType, Integer quantity,
                                 String remark, String prescriptionNo, String transferNo, String reason);
    /**
     * 以批次数据为主刷新药品库存并生成预警
     * @param drugId 药品ID，如果为空则同步所有药品
     */
    @Transactional(rollbackFor = Exception.class)
    void refreshStockAndCreateWarning(Long drugId);
    /**
     * 统计批次总数（未删除）
     * @return 批次总数
     */
    long count();

}