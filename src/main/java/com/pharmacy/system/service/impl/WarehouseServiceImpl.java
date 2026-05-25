package com.pharmacy.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.pharmacy.system.common.BusinessException;
import com.pharmacy.system.common.utils.RetryHelper;
import com.pharmacy.system.common.utils.TransactionUtils;
import com.pharmacy.system.entity.*;
import com.pharmacy.system.entity.dto.DrugBatchDTO;
import com.pharmacy.system.entity.dto.WarehouseStockUpdateRequest;
import com.pharmacy.system.entity.dto.WarehouseTransferRequest;
import com.pharmacy.system.entity.query.*;
import com.pharmacy.system.entity.request.WarehouseTransferUpdateRequest;
import com.pharmacy.system.entity.vo.*;
import com.pharmacy.system.mapper.*;
import com.pharmacy.system.service.DrugBatchService;
import com.pharmacy.system.service.DrugWarningService;
import com.pharmacy.system.service.WarehouseService;
import com.pharmacy.system.service.WarningAsyncService;
import jakarta.annotation.Resource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class WarehouseServiceImpl extends ServiceImpl<WarehouseMapper, Warehouse> implements WarehouseService {

    private final WarehouseMapper warehouseMapper;
    private final WarehouseDrugStockMapper warehouseDrugStockMapper;
    private final WarehouseTransferMapper warehouseTransferMapper;
    private final DrugMapper drugMapper;
    private final DrugBatchMapper drugBatchMapper;
    private final DrugWarningService drugWarningService;

    @Resource
    private WarningAsyncService warningAsyncService;

    @Lazy
    @Autowired
    private DrugBatchService drugBatchService;



    @Override
    public IPage<Warehouse> getWarehousePage(WarehouseQuery query) {
        Page<Warehouse> page = new Page<>(query.getPageNum(), query.getPageSize());
        return warehouseMapper.selectWarehousePage(page, query);
    }

    @Override
    public Warehouse getWarehouseByCode(String warehouseCode) {
        return warehouseMapper.selectByWarehouseCode(warehouseCode);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean saveWarehouse(Warehouse warehouse) {
        // 检查仓库编码是否重复
        if (checkWarehouseCodeExists(warehouse.getWarehouseCode(), null)) {
            throw new BusinessException(400, "仓库编码已存在");
        }

        // 设置默认值
        if (warehouse.getStatus() == null) {
            warehouse.setStatus((byte) 1);
        }
        if (warehouse.getCapacity() == null) {
            warehouse.setCapacity(1000); // 默认容量
        }

        return this.save(warehouse);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateWarehouse(Warehouse warehouse) {
        // 编码唯一性校验只进行一次（不因重试而反复校验）
        if (checkWarehouseCodeExists(warehouse.getWarehouseCode(), warehouse.getId())) {
            throw new BusinessException(400, "仓库编码已存在");
        }
        return RetryHelper.retryOnOptimisticLock(() -> {
            Warehouse latest = this.getById(warehouse.getId());
            if (latest == null) {
                throw new BusinessException(404, "仓库不存在");
            }
            if (warehouse.getStatus() != null && warehouse.getStatus() == 3 && latest.getCurrentQuantity() > 0) {
                throw new BusinessException(400, "仓库仍有库存，无法停用");
            }
            // 仅覆盖允许修改的字段
            latest.setWarehouseName(warehouse.getWarehouseName());
            latest.setWarehouseCode(warehouse.getWarehouseCode());
            latest.setLocation(warehouse.getLocation());
            latest.setManager(warehouse.getManager());
            latest.setPhone(warehouse.getPhone());
            latest.setStatus(warehouse.getStatus());
            latest.setCapacity(warehouse.getCapacity());
            latest.setRemark(warehouse.getRemark());
            latest.setUpdateTime(LocalDateTime.now());
            boolean success = this.updateById(latest);
            if (!success) {
                throw new OptimisticLockingFailureException("更新仓库失败");
            }
            return true;
        }, 3);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteWarehouse(Long id) {
        return RetryHelper.retryOnOptimisticLock(() -> {
            Warehouse latest = this.getById(id);
            if (latest == null) {
                throw new BusinessException(404, "仓库不存在");
            }
            if (latest.getCurrentQuantity() > 0) {
                throw new BusinessException(400, "仓库仍有库存，无法删除");
            }
            LambdaQueryWrapper<WarehouseDrugStock> stockWrapper = new LambdaQueryWrapper<>();
            stockWrapper.eq(WarehouseDrugStock::getWarehouseId, id);
            Long stockCount = warehouseDrugStockMapper.selectCount(stockWrapper);
            if (stockCount > 0) {
                throw new BusinessException(400, "仓库仍有药品库存记录，无法删除");
            }
            latest.setIsDeleted(1);
            boolean success = this.updateById(latest);
            if (!success) {
                throw new OptimisticLockingFailureException("删除仓库失败");
            }
            return true;
        }, 3);
    }

    @Override
    public boolean checkWarehouseCodeExists(String warehouseCode, Long excludeId) {
        LambdaQueryWrapper<Warehouse> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Warehouse::getWarehouseCode, warehouseCode)
                .eq(Warehouse::getIsDeleted, 0);

        if (excludeId != null) {
            wrapper.ne(Warehouse::getId, excludeId);
        }

        return this.count(wrapper) > 0;
    }

    @Override
    public IPage<WarehouseDrugStockVO> getWarehouseStockPage(WarehouseStockQuery query) {
        Page<WarehouseDrugStockVO> page = new Page<>(query.getPageNum(), query.getPageSize());
        return warehouseDrugStockMapper.selectWarehouseStockPage(page, query);
    }

    @Override
    public WarehouseDrugStockVO getWarehouseStock(Long warehouseId, Long drugId) {
        WarehouseDrugStock stock = warehouseDrugStockMapper.selectByWarehouseAndDrug(warehouseId, drugId);
        if (stock == null) {
            // 如果记录不存在，创建默认记录
            stock = new WarehouseDrugStock();
            stock.setWarehouseId(warehouseId);
            stock.setDrugId(drugId);
            stock.setStockQuantity(0);
            stock.setSafetyStock(0);
            stock.setStockValue(BigDecimal.ZERO);
            stock.setVersion(0);

            // 获取药品信息设置安全库存
            Drug drug = drugMapper.selectById(drugId);
            if (drug != null) {
                stock.setSafetyStock(drug.getSafetyStock() != null ? drug.getSafetyStock() : 0);
            }

            warehouseDrugStockMapper.insert(stock);
        }

        // 转换为VO
        WarehouseDrugStockVO vo = convertToStockVO(stock);

        // 设置药品信息
        Drug drug = drugMapper.selectById(drugId);
        if (drug != null) {
            vo.setDrugName(drug.getName());
            vo.setDrugCode(drug.getDrugCode());
            vo.setSpecification(drug.getSpecification());
        }

        // 设置仓库信息
        Warehouse warehouse = this.getById(warehouseId);
        if (warehouse != null) {
            vo.setWarehouseName(warehouse.getWarehouseName());
            vo.setWarehouseCode(warehouse.getWarehouseCode());
        }

        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateWarehouseStock(WarehouseStockUpdateRequest request) {
        if (request.getWarehouseId() == null || request.getDrugId() == null) {
            throw new BusinessException(400, "仓库ID和药品ID不能为空");
        }
        Warehouse warehouse = this.getById(request.getWarehouseId());
        if (warehouse == null || warehouse.getIsDeleted() == 1) {
            throw new BusinessException(404, "仓库不存在或已删除");
        }
        Drug drug = drugMapper.selectById(request.getDrugId());
        if (drug == null || drug.getIsDeleted() == 1) {
            throw new BusinessException(404, "药品不存在或已删除");
        }

        // 获取或创建库存记录
        WarehouseDrugStock stock = warehouseDrugStockMapper.selectByWarehouseAndDrug(
                request.getWarehouseId(), request.getDrugId());
        Integer oldQuantity = 0;
        if (stock == null) {
            stock = new WarehouseDrugStock();
            stock.setWarehouseId(request.getWarehouseId());
            stock.setDrugId(request.getDrugId());
            stock.setSafetyStock(drug.getSafetyStock() != null ? drug.getSafetyStock() : 0);
            stock.setStockValue(BigDecimal.ZERO);
            stock.setVersion(0);
            warehouseDrugStockMapper.insert(stock);
            stock = warehouseDrugStockMapper.selectById(stock.getId());
        } else {
            oldQuantity = stock.getStockQuantity();
        }

        Integer newQuantity;
        if (Boolean.TRUE.equals(request.getIsIncrement())) {
            newQuantity = stock.getStockQuantity() + request.getStockQuantity();
            if (newQuantity < 0) {
                throw new BusinessException(400, "库存数量不能为负数");
            }
        } else {
            newQuantity = request.getStockQuantity();
        }
        if (stock.getMaxStock() != null && newQuantity > stock.getMaxStock()) {
            throw new BusinessException(400, "库存数量超过最大库存限制: " + stock.getMaxStock());
        }

        Integer quantityChange = newQuantity - stock.getStockQuantity();
        if (quantityChange > 0) {
            int result = warehouseMapper.checkWarehouseCapacity(request.getWarehouseId(), quantityChange);
            if (result <= 0) {
                throw new BusinessException(400, "仓库容量不足，无法增加库存");
            }
        }

        BigDecimal newStockValue = drug.getUnitPrice() != null ?
                drug.getUnitPrice().multiply(BigDecimal.valueOf(newQuantity)) : BigDecimal.ZERO;

        // ========== 乐观锁重试更新库存数量 ==========
        int maxRetries = 3;
        for (int attempt = 0; attempt < maxRetries; attempt++) {
            // 重新获取最新版本
            WarehouseDrugStock latestStock = warehouseDrugStockMapper.selectById(stock.getId());
            if (latestStock == null) {
                throw new BusinessException(500, "库存记录不存在");
            }
            Integer latestVersion = latestStock.getVersion();
            int updateResult = warehouseDrugStockMapper.updateStockQuantity(
                    stock.getId(), newQuantity, latestVersion, latestVersion + 1);
            if (updateResult > 0) {
                stock = latestStock; // 更新引用
                break;
            }
            // 版本冲突重试
            if (attempt == maxRetries - 1) {
                throw new BusinessException(400, "库存更新失败，可能已被其他用户修改");
            }
        }
        // ===========================================

        // 更新仓库当前库存数量（原子操作）
        if (quantityChange != 0) {
            warehouseMapper.updateCurrentQuantity(request.getWarehouseId(), quantityChange);
        }

        // 更新库存价值（带乐观锁，失败则回滚事务，前面数量更新也会回滚）
        int valueUpdated = 0;
        for (int attempt = 0; attempt < maxRetries; attempt++) {
            WarehouseDrugStock latestStock = warehouseDrugStockMapper.selectById(stock.getId());
            if (latestStock == null) break;
            LambdaUpdateWrapper<WarehouseDrugStock> valueWrapper = new LambdaUpdateWrapper<>();
            valueWrapper.eq(WarehouseDrugStock::getId, stock.getId())
                    .eq(WarehouseDrugStock::getVersion, latestStock.getVersion())
                    .set(WarehouseDrugStock::getStockValue, newStockValue)
                    .set(WarehouseDrugStock::getVersion, latestStock.getVersion() + 1);
            valueUpdated = warehouseDrugStockMapper.update(null, valueWrapper);
            if (valueUpdated > 0) break;
            if (attempt == maxRetries - 1) {
                throw new BusinessException(400, "更新库存价值失败，可能已被其他用户修改");
            }
        }

        log.info("仓库库存更新成功，仓库ID: {}, 药品ID: {}, 旧数量: {}, 新数量: {}",
                request.getWarehouseId(), request.getDrugId(), oldQuantity, newQuantity);
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean batchUpdateWarehouseStock(List<WarehouseStockUpdateRequest> requests) {
        if (requests == null || requests.isEmpty()) {
            throw new BusinessException(400, "批量更新请求不能为空");
        }

        for (WarehouseStockUpdateRequest request : requests) {
            updateWarehouseStock(request);
        }

        return true;
    }

    @Override
    public List<WarehouseDrugStockVO> getBelowSafetyStock(Long warehouseId) {
        List<WarehouseDrugStockVO> stocks = warehouseDrugStockMapper.selectBelowSafetyStock(warehouseId);

        // 补充药品信息
        for (WarehouseDrugStockVO stock : stocks) {
            Drug drug = drugMapper.selectById(stock.getDrugId());
            if (drug != null) {
                stock.setDrugName(drug.getName());
                stock.setDrugCode(drug.getDrugCode());
                stock.setSpecification(drug.getSpecification());
            }

            Warehouse warehouse = this.getById(warehouseId);
            if (warehouse != null) {
                stock.setWarehouseName(warehouse.getWarehouseName());
                stock.setWarehouseCode(warehouse.getWarehouseCode());
            }
        }

        return stocks;
    }

    @Override
    public List<WarehouseDrugStockVO> getAboveMaxStock(Long warehouseId) {
        List<WarehouseDrugStockVO> stocks = warehouseDrugStockMapper.selectAboveMaxStock(warehouseId);

        // 补充药品信息
        for (WarehouseDrugStockVO stock : stocks) {
            Drug drug = drugMapper.selectById(stock.getDrugId());
            if (drug != null) {
                stock.setDrugName(drug.getName());
                stock.setDrugCode(drug.getDrugCode());
                stock.setSpecification(drug.getSpecification());
            }

            Warehouse warehouse = this.getById(warehouseId);
            if (warehouse != null) {
                stock.setWarehouseName(warehouse.getWarehouseName());
                stock.setWarehouseCode(warehouse.getWarehouseCode());
            }
        }

        return stocks;
    }

    @Override
    public Map<String, Object> getWarehouseStockSummary(Long warehouseId) {
        WarehouseStockSummaryVO summary = warehouseMapper.selectWarehouseStockSummary(warehouseId);

        Map<String, Object> result = new HashMap<>();
        result.put("totalDrugs", summary.getTotalDrugs());
        result.put("totalQuantity", summary.getTotalQuantity());
        result.put("totalValue", summary.getTotalValue());
        result.put("belowSafetyStock", summary.getBelowSafetyStock());
        result.put("aboveMaxStock", summary.getAboveMaxStock());

        return result;
    }

    @Override
    public BigDecimal calculateWarehouseStockValue(Long warehouseId) {
        return warehouseDrugStockMapper.calculateWarehouseStockValue(warehouseId);
    }

    @Override
    public IPage<WarehouseTransferVO> getTransferPage(WarehouseTransferQuery query) {
        Page<WarehouseTransferVO> page = new Page<>(query.getPageNum(), query.getPageSize());
        return warehouseTransferMapper.selectTransferPage(page, query);
    }
/*
创建调配单即锁定可用库存，完成时实际扣减，取消时释放，避免超卖。
 */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public WarehouseTransferVO createTransfer(WarehouseTransferRequest request) {
        // 验证源仓库和目标仓库
        if (request.getSourceWarehouseId().equals(request.getTargetWarehouseId())) {
            throw new BusinessException(400, "源仓库和目标仓库不能相同");
        }

        Warehouse sourceWarehouse = this.getById(request.getSourceWarehouseId());
        Warehouse targetWarehouse = this.getById(request.getTargetWarehouseId());

        if (sourceWarehouse == null || sourceWarehouse.getIsDeleted() == 1) {
            throw new BusinessException(404, "源仓库不存在或已删除");
        }
        if (targetWarehouse == null || targetWarehouse.getIsDeleted() == 1) {
            throw new BusinessException(404, "目标仓库不存在或已删除");
        }

        // 验证药品存在
        Drug drug = drugMapper.selectById(request.getDrugId());
        if (drug == null || drug.getIsDeleted() == 1) {
            throw new BusinessException(404, "药品不存在或已删除");
        }

        // 检查源仓库库存是否足够
        WarehouseDrugStock sourceStock = warehouseDrugStockMapper.selectByWarehouseAndDrug(
                request.getSourceWarehouseId(), request.getDrugId());

        if (sourceStock == null || sourceStock.getStockQuantity() < request.getTransferQuantity()) {
            throw new BusinessException(400, "源仓库库存不足");
        }
        // 锁定库存（原子操作）
        int locked = warehouseDrugStockMapper.lockStock(
                request.getSourceWarehouseId(), request.getDrugId(), request.getTransferQuantity());
        if (locked == 0) {
            throw new BusinessException(400, "锁定库存失败，可能库存已被占用");
        }
        // 检查目标仓库容量是否足够
        if (!checkCapacity(request.getTargetWarehouseId(), request.getTransferQuantity())) {
            throw new BusinessException(400, "目标仓库容量不足");
        }

        // 处理批次信息
        Long batchId = request.getBatchId();

        if (batchId == null) {
            // 如果没有指定批次，自动寻找可用批次
            try {
                // 调用 selectAvailableBatchForDrug 方法选择批次
                DrugBatchDTO selectedBatch = drugBatchService.selectAvailableBatchForDrug(
                        request.getDrugId(),
                        request.getSourceWarehouseId(),
                        request.getTransferQuantity()
                );

                if (selectedBatch == null) {
                    throw new BusinessException(400, "没有找到足够的可用批次");
                }

                batchId = selectedBatch.getId();
                log.info("自动选择批次ID: {} 用于出库，批次号: {}",
                        batchId, selectedBatch.getBatchNumber());

            } catch (BusinessException e) {
                // 如果单个批次不够，需要从多个批次扣减
                // 这里可以添加多批次扣减逻辑，或者直接抛出异常
                throw new BusinessException(400,
                        String.format("无法找到足够库存的批次。药品ID: %d, 需要数量: %d",
                                request.getDrugId(), request.getTransferQuantity()));
            }
        } else {
            // 如果指定了批次，检查批次信息
            DrugBatch batch = drugBatchMapper.selectById(batchId);
            if (batch == null || batch.getIsDeleted() == 1) {
                throw new BusinessException(404, "批次不存在或已删除");
            }

            // 检查批次是否在源仓库
            if (!batch.getWarehouseId().equals(request.getSourceWarehouseId())) {
                throw new BusinessException(400, "批次不在源仓库中");
            }

            // 检查批次库存是否足够
            if (batch.getStockQuantity() < request.getTransferQuantity()) {
                throw new BusinessException(400, "批次库存不足");
            }
        }

        // 生成调配单号
        String transferNo = warehouseTransferMapper.generateTransferNo();

        // 创建调配记录
        WarehouseTransfer transfer = new WarehouseTransfer();
        transfer.setTransferNo(transferNo);
        transfer.setSourceWarehouseId(request.getSourceWarehouseId());
        transfer.setTargetWarehouseId(request.getTargetWarehouseId());
        transfer.setDrugId(request.getDrugId());
        transfer.setBatchId(batchId);  // 使用确定后的批次ID
        transfer.setTransferQuantity(request.getTransferQuantity());
        transfer.setTransferReason(request.getTransferReason());
        transfer.setTransferStatus((byte) 1); // 待执行
        transfer.setOperatorId(request.getOperatorId());
        transfer.setOperatorName(request.getOperatorName());

        warehouseTransferMapper.insert(transfer);

        // 获取完整的VO信息
        WarehouseTransferVO vo = convertToTransferVO(transfer);

        // 设置关联信息
        vo.setDrugName(drug.getName());
        vo.setDrugCode(drug.getDrugCode());
        vo.setSourceWarehouseName(sourceWarehouse.getWarehouseName());
        vo.setTargetWarehouseName(targetWarehouse.getWarehouseName());

        if (batchId != null) {
            DrugBatch batch = drugBatchMapper.selectById(batchId);
            if (batch != null) {
                vo.setBatchNumber(batch.getBatchNumber());
            }
        }

        log.info("创建仓库调配单成功，调配单号: {}, 药品: {}, 数量: {}, 批次ID: {}",
                transferNo, drug.getName(), request.getTransferQuantity(), batchId);

        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean executeTransfer(Long transferId) {
        return RetryHelper.retryOnOptimisticLock(() -> {
            WarehouseTransfer latest = warehouseTransferMapper.selectById(transferId);
            if (latest == null || latest.getIsDeleted() == 1) {
                throw new BusinessException(404, "调配记录不存在或已删除");
            }
            if (latest.getTransferStatus() != 1) {
                throw new BusinessException(400, "只有待执行的调配单可以执行");
            }
            int updateResult = warehouseTransferMapper.updateTransferStatus(transferId, (byte) 1, (byte) 2);
            if (updateResult == 0) {
                throw new OptimisticLockingFailureException("更新调配状态失败");
            }
            log.info("开始执行仓库调配，调配单号: {}", latest.getTransferNo());
            return true;
        }, 3);
    }


    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean completeTransfer(Long transferId) {
        WarehouseTransfer transfer = warehouseTransferMapper.selectById(transferId);
        if (transfer == null || transfer.getIsDeleted() == 1) {
            throw new BusinessException(404, "调配记录不存在或已删除");
        }
        if (transfer.getTransferStatus() != 2) {
            throw new BusinessException(400, "只有执行中的调配单可以完成");
        }

        try {
            Drug drug = drugMapper.selectById(transfer.getDrugId());
            if (drug == null) throw new BusinessException(404, "药品不存在");

            // ========== 预警准备：计算操作前库存（基于批次汇总） ==========
            final int oldTotalStock = drug.getStockQuantity();
            final int newTotalStock = oldTotalStock;   // 调配不改变总库存

            final int oldSourceStock = drugBatchMapper.selectList(
                    new LambdaQueryWrapper<DrugBatch>()
                            .eq(DrugBatch::getDrugId, transfer.getDrugId())
                            .eq(DrugBatch::getWarehouseId, transfer.getSourceWarehouseId())
                            .eq(DrugBatch::getIsDeleted, 0)
                            .eq(DrugBatch::getStatus, 1)
            ).stream().mapToInt(DrugBatch::getStockQuantity).sum();

            final int oldTargetStock = drugBatchMapper.selectList(
                    new LambdaQueryWrapper<DrugBatch>()
                            .eq(DrugBatch::getDrugId, transfer.getDrugId())
                            .eq(DrugBatch::getWarehouseId, transfer.getTargetWarehouseId())
                            .eq(DrugBatch::getIsDeleted, 0)
                            .eq(DrugBatch::getStatus, 1)
            ).stream().mapToInt(DrugBatch::getStockQuantity).sum();
            // ============================================================

            // 查询源仓库可用批次（按效期升序）
            LambdaQueryWrapper<DrugBatch> batchWrapper = new LambdaQueryWrapper<>();
            batchWrapper.eq(DrugBatch::getDrugId, transfer.getDrugId())
                    .eq(DrugBatch::getWarehouseId, transfer.getSourceWarehouseId())
                    .eq(DrugBatch::getIsDeleted, 0)
                    .eq(DrugBatch::getStatus, 1)
                    .gt(DrugBatch::getStockQuantity, 0)
                    .orderByAsc(DrugBatch::getExpiryDate);
            List<DrugBatch> batches = drugBatchMapper.selectList(batchWrapper);
            if (batches.isEmpty()) throw new BusinessException(400, "源仓库没有可用批次");

            int totalStock = batches.stream().mapToInt(DrugBatch::getStockQuantity).sum();
            if (totalStock < transfer.getTransferQuantity()) {
                throw new BusinessException(400, String.format("批次总库存不足，需要%d，总库存%d",
                        transfer.getTransferQuantity(), totalStock));
            }

            int remaining = transfer.getTransferQuantity();
            Map<Long, Integer> sourceDeductMap = new LinkedHashMap<>();
            List<DrugBatch> deductedBatches = new ArrayList<>();
            String transferNo = transfer.getTransferNo();

            // ========== 源仓库扣减：直接更新 drug_batch 表 ==========
            for (DrugBatch batch : batches) {
                if (remaining <= 0) break;
                int deduct = Math.min(remaining, batch.getStockQuantity());
                int newStock = batch.getStockQuantity() - deduct;

                // 构建更新对象（乐观锁）
                DrugBatch update = new DrugBatch();
                update.setId(batch.getId());
                update.setStockQuantity(newStock);
                update.setVersion(batch.getVersion());
                if (newStock == 0) {
                    update.setStatus((byte) 2); // 已出库
                }

                boolean success = drugBatchMapper.updateById(update) > 0;
                if (!success) {
                    // 回滚已扣减的批次（直接更新，恢复原库存和状态）
                    for (Map.Entry<Long, Integer> entry : sourceDeductMap.entrySet()) {
                        DrugBatch rollbackBatch = drugBatchMapper.selectById(entry.getKey());
                        if (rollbackBatch != null) {
                            DrugBatch rollback = new DrugBatch();
                            rollback.setId(rollbackBatch.getId());
                            rollback.setStockQuantity(rollbackBatch.getStockQuantity() + entry.getValue());
                            rollback.setStatus((byte) 1);
                            drugBatchMapper.updateById(rollback);
                        }
                    }
                    throw new BusinessException(400, "批次扣减失败，请重试");
                }

                // 记录库存变动流水（原 updateBatchStock 内部逻辑，这里显式补充）
                // 参数说明：批次对象，变动类型，变动数量绝对值，备注，处方号，调配号，原因
                drugBatchService.recordInventoryMovement(batch, "OUT", deduct,
                        "调配出库（多批次）", null, transferNo, "仓库调配出库");

                sourceDeductMap.put(batch.getId(), deduct);
                deductedBatches.add(batch);
                remaining -= deduct;
            }
            if (remaining > 0) {
                for (Map.Entry<Long, Integer> entry : sourceDeductMap.entrySet()) {
                    DrugBatch rollbackBatch = drugBatchMapper.selectById(entry.getKey());
                    if (rollbackBatch != null) {
                        DrugBatch rollback = new DrugBatch();
                        rollback.setId(rollbackBatch.getId());
                        rollback.setStockQuantity(rollbackBatch.getStockQuantity() + entry.getValue());
                        rollback.setStatus((byte) 1);
                        drugBatchMapper.updateById(rollback);
                    }
                }
                throw new BusinessException(400, "批次库存不足，无法完成调配");
            }

            // ========== 目标仓库创建批次（保持不变） ==========
            for (DrugBatch sourceBatch : deductedBatches) {
                int deductQty = sourceDeductMap.get(sourceBatch.getId());
                DrugBatch newBatch = new DrugBatch();
                BeanUtils.copyProperties(sourceBatch, newBatch,
                        "id", "stockQuantity", "warehouseId", "version", "createTime", "updateTime");
                newBatch.setWarehouseId(transfer.getTargetWarehouseId());
                newBatch.setStockQuantity(deductQty);
                int affected = drugBatchMapper.insertOrUpdate(newBatch);
                if (affected == 0) {
                    // 回滚已扣减批次
                    for (Map.Entry<Long, Integer> entry : sourceDeductMap.entrySet()) {
                        DrugBatch rollbackBatch = drugBatchMapper.selectById(entry.getKey());
                        if (rollbackBatch != null) {
                            DrugBatch rollback = new DrugBatch();
                            rollback.setId(rollbackBatch.getId());
                            rollback.setStockQuantity(rollbackBatch.getStockQuantity() + entry.getValue());
                            rollback.setStatus((byte) 1);
                            drugBatchMapper.updateById(rollback);
                        }
                    }
                    throw new BusinessException(400, "目标仓库批次处理失败");
                }
            }

            // ========== 释放仓库锁定库存（原逻辑，不再冲突） ==========
            int released = warehouseDrugStockMapper.completeTransferStock(
                    transfer.getSourceWarehouseId(), transfer.getDrugId(), transfer.getTransferQuantity());
            if (released == 0) {
                for (Map.Entry<Long, Integer> entry : sourceDeductMap.entrySet()) {
                    DrugBatch rollbackBatch = drugBatchMapper.selectById(entry.getKey());
                    if (rollbackBatch != null) {
                        DrugBatch rollback = new DrugBatch();
                        rollback.setId(rollbackBatch.getId());
                        rollback.setStockQuantity(rollbackBatch.getStockQuantity() + entry.getValue());
                        rollback.setStatus((byte) 1);
                        drugBatchMapper.updateById(rollback);
                    }
                }
                throw new BusinessException(400, "释放仓库库存锁定失败，请重试");
            }
            try {
                adjustStockFromBatchChange(
                        transfer.getTargetWarehouseId(),
                        transfer.getDrugId(),
                        null,
                        transfer.getTransferQuantity()
                );
                log.info("目标仓库库存同步成功，仓库ID: {}, 药品ID: {}, 数量: {}",
                        transfer.getTargetWarehouseId(), transfer.getDrugId(), transfer.getTransferQuantity());
            } catch (Exception e) {
                log.error("目标仓库库存同步失败，调配单号: {}", transfer.getTransferNo(), e);
                // 根据业务决定是否回滚，这里选择记录日志并继续
            }

            // ========== 更新调配单状态（乐观锁重试） ==========
            int maxRetries = 3;
            for (int attempt = 0; attempt < maxRetries; attempt++) {
                WarehouseTransfer latest = warehouseTransferMapper.selectById(transferId);
                if (latest == null || latest.getIsDeleted() == 1) {
                    throw new BusinessException(404, "调配记录不存在");
                }
                if (latest.getTransferStatus() != 2) {
                    throw new BusinessException(400, "调配状态异常");
                }
                latest.setTransferStatus((byte) 3);
                try {
                    if (warehouseTransferMapper.updateById(latest) > 0) break;
                } catch (OptimisticLockingFailureException e) {
                    if (attempt == maxRetries - 1) throw new BusinessException("状态更新失败，请重试");
                    continue;
                }
                if (attempt == maxRetries - 1) throw new BusinessException("状态更新失败");
            }

            // ========== 事务提交后统一异步预警 ==========
            TransactionUtils.afterCommit(() -> {
                warningAsyncService.triggerAsyncForTransfer(
                        transfer.getDrugId(),
                        oldTotalStock, newTotalStock,
                        transfer.getSourceWarehouseId(), oldSourceStock,
                        transfer.getTargetWarehouseId(), oldTargetStock
                );
            });

            log.info("完成仓库调配，单号: {}", transfer.getTransferNo());
            return true;
        } catch (Exception e) {
            warehouseTransferMapper.updateTransferStatus(transferId, (byte) 2, (byte) 1);
            log.error("调配完成失败，单号: {}", transfer.getTransferNo(), e);
            throw e;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean cancelTransfer(Long transferId, String reason) {
        return RetryHelper.retryOnOptimisticLock(() -> {
            WarehouseTransfer latest = warehouseTransferMapper.selectById(transferId);
            if (latest == null || latest.getIsDeleted() == 1) {
                throw new BusinessException(404, "调配记录不存在或已删除");
            }
            if (latest.getTransferStatus() != 1 && latest.getTransferStatus() != 2) {
                throw new BusinessException(400, "只有待执行和执行中的调配单可以取消");
            }
            // 释放锁定
            int unlocked = warehouseDrugStockMapper.unlockStock(
                    latest.getSourceWarehouseId(), latest.getDrugId(), latest.getTransferQuantity());
            if (unlocked == 0) {
                log.warn("释放锁定失败，调配单号: {}, 可能锁定已被释放", latest.getTransferNo());
                // 根据业务需要决定是否抛出异常，这里保持原逻辑，仅记录日志
            }
            latest.setTransferStatus((byte) 4);
            if (warehouseTransferMapper.updateById(latest) == 0) {
                throw new OptimisticLockingFailureException("取消失败");
            }
            // 更新备注
            String newReason = (latest.getTransferReason() != null ? latest.getTransferReason() + "，" : "") +
                    "取消原因：" + reason;
            latest.setTransferReason(newReason);
            if (warehouseTransferMapper.updateById(latest) == 0) {
                throw new OptimisticLockingFailureException("取消备注更新失败");
            }
            log.info("取消仓库调配，调配单号: {}, 原因: {}", latest.getTransferNo(), reason);
            return true;
        }, 3);
    }

    @Override
    public List<WarehouseTransferVO> getPendingTransfers() {
        List<WarehouseTransfer> transfers = warehouseTransferMapper.selectPendingTransfers();
        return transfers.stream().map(this::convertToTransferVO).collect(Collectors.toList());
    }

    @Override
    public Map<String, Object> getWarehouseCapacity(Long warehouseId) {
        WarehouseCapacityVO capacity = warehouseMapper.selectWarehouseCapacity(warehouseId);

        Map<String, Object> result = new HashMap<>();
        result.put("capacity", capacity.getCapacity());
        result.put("currentQuantity", capacity.getCurrentQuantity());
        result.put("availableCapacity", capacity.getAvailableCapacity());
        result.put("usageRate", capacity.getUsageRate());
        result.put("usageLevel", capacity.getUsageLevel());

        return result;
    }

    @Override
    public List<Map<String, Object>> getAllWarehouseCapacity() {
        List<WarehouseCapacityVO> capacities = warehouseMapper.selectAllWarehouseCapacity();

        return capacities.stream().map(capacity -> {
            Map<String, Object> map = new HashMap<>();
            map.put("warehouseId", capacity.getWarehouseId());
            map.put("warehouseName", capacity.getWarehouseName());
            map.put("capacity", capacity.getCapacity());
            map.put("currentQuantity", capacity.getCurrentQuantity());
            map.put("availableCapacity", capacity.getAvailableCapacity());
            map.put("usageRate", capacity.getUsageRate());
            map.put("usageLevel", capacity.getUsageLevel());
            return map;
        }).collect(Collectors.toList());
    }

    @Override
    public boolean checkCapacity(Long warehouseId, Integer requiredCapacity) {
        int result = warehouseMapper.checkWarehouseCapacity(warehouseId, requiredCapacity);
        return result > 0;
    }

    @Override
    public List<Map<String, Object>> getDrugStockDistribution(Long drugId) {
        List<DrugStockDistributionVO> distribution = warehouseDrugStockMapper.selectDrugStockDistribution(drugId);

        return distribution.stream().map(item -> {
            Map<String, Object> map = new HashMap<>();
            map.put("warehouseId", item.getWarehouseId());
            map.put("warehouseName", item.getWarehouseName());
            map.put("stockQuantity", item.getStockQuantity());
            map.put("safetyStock", item.getSafetyStock());
            map.put("maxStock", item.getMaxStock());
            map.put("stockValue", item.getStockValue());
            map.put("isBelowSafety", item.getIsBelowSafety());
            map.put("isAboveMax", item.getIsAboveMax());
            return map;
        }).collect(Collectors.toList());
    }


    @Override
    @Transactional(rollbackFor = Exception.class)
    public void refreshWarehouseStockFromBatches(Long warehouseId, Long drugId) {
        log.info("【刷新仓库库存】开始，仓库ID: {}, 药品ID: {}", warehouseId, drugId);
        try {
            // 1. 删除无效记录（无有效批次的库存记录）
            int deletedCount = warehouseMapper.deleteInvalidStockRecords(warehouseId, drugId);
            if (deletedCount > 0) {
                log.info("【删除无效记录】删除了 {} 条无效的仓库药品库存记录", deletedCount);
            }

            // 2. 基于有效批次刷新库存（插入/更新）
            int insertedCount = warehouseMapper.refreshWarehouseStockFromBatches(warehouseId, drugId);
            log.info("【刷新库存记录】更新/插入了 {} 条记录", insertedCount);

            // 3. 更新仓库总库存
            int updatedCount = warehouseMapper.updateWarehouseTotalStock();
            log.info("【刷新仓库总库存】更新了 {} 个仓库的总库存", updatedCount);

            // ========== 新增：刷新后触发仓库级预警检查 ==========
            try {
                if (drugId != null) {
                    // 刷新单个药品的库存预警
                    WarehouseDrugStock stock = warehouseDrugStockMapper.selectOne(
                            new LambdaQueryWrapper<WarehouseDrugStock>()
                                    .eq(WarehouseDrugStock::getWarehouseId, warehouseId)
                                    .eq(WarehouseDrugStock::getDrugId, drugId)
                    );
                    if (stock != null) {
                        Drug drug = drugMapper.selectById(drugId);
                        if (drug != null) {
                            Integer currentStock = stock.getStockQuantity();
                            // 传入新旧库存相同，触发“持续低于”逻辑（如果低于安全库存则生成预警，否则解除预警）
                            drugWarningService.checkWarehouseLowStock(drug, warehouseId, currentStock, currentStock);
                        }
                    }
                } else {
                    // 刷新所有药品时，查询该仓库所有库存记录
                    List<WarehouseDrugStock> stocks = warehouseDrugStockMapper.selectList(
                            new LambdaQueryWrapper<WarehouseDrugStock>()
                                    .eq(WarehouseDrugStock::getWarehouseId, warehouseId)
                    );
                    for (WarehouseDrugStock stock : stocks) {
                        Drug drug = drugMapper.selectById(stock.getDrugId());
                        if (drug != null) {
                            Integer currentStock = stock.getStockQuantity();
                            drugWarningService.checkWarehouseLowStock(drug, warehouseId, currentStock, currentStock);
                        }
                    }
                }
            } catch (Exception e) {
                log.error("刷新后仓库级预警检查失败，仓库ID: {}, 药品ID: {}", warehouseId, drugId, e);
            }
// ================================================
            log.info("【刷新完成】仓库ID: {}, 药品ID: {}", warehouseId, drugId);
        } catch (Exception e) {
            log.error("【刷新失败】仓库ID: {}, 药品ID: {}, 错误: {}", warehouseId, drugId, e.getMessage(), e);
            throw new BusinessException(500, "刷新仓库库存失败: " + e.getMessage());
        }
    }
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateTransfer(Long transferId, WarehouseTransferUpdateRequest request) {
        WarehouseTransfer transfer = warehouseTransferMapper.selectById(transferId);
        if (transfer == null || transfer.getIsDeleted() == 1) {
            throw new BusinessException(404, "调配单不存在");
        }
        if (transfer.getTransferStatus() != 1) {
            throw new BusinessException(400, "只有待执行的调配单可以编辑");
        }
        Warehouse targetWarehouse = this.getById(request.getTargetWarehouseId());
        if (targetWarehouse == null || targetWarehouse.getIsDeleted() == 1) {
            throw new BusinessException(404, "目标仓库不存在");
        }
        WarehouseDrugStock sourceStock = warehouseDrugStockMapper.selectByWarehouseAndDrug(
                transfer.getSourceWarehouseId(), transfer.getDrugId());
        if (sourceStock == null) {
            throw new BusinessException(400, "源仓库库存记录不存在");
        }
        Integer oldTransferQuantity = transfer.getTransferQuantity();
        int needExtra = request.getTransferQuantity() - oldTransferQuantity;
        if (needExtra > 0) {
            int availableStock = sourceStock.getStockQuantity() - (sourceStock.getLockedQuantity() - oldTransferQuantity);
            if (availableStock < needExtra) {
                throw new BusinessException(400, "源仓库库存不足，当前可用库存: " + availableStock + "，额外需要: " + needExtra);
            }
        }
        if (!checkCapacity(request.getTargetWarehouseId(), request.getTransferQuantity())) {
            throw new BusinessException(400, "目标仓库容量不足");
        }

        // ========== 乐观锁重试更新调配单 ==========
        int maxRetries = 3;
        for (int attempt = 0; attempt < maxRetries; attempt++) {
            WarehouseTransfer latest = warehouseTransferMapper.selectById(transferId);
            if (latest == null || latest.getIsDeleted() == 1) {
                throw new BusinessException(404, "调配单不存在");
            }
            LambdaUpdateWrapper<WarehouseTransfer> updateWrapper = new LambdaUpdateWrapper<>();
            updateWrapper.eq(WarehouseTransfer::getId, transferId)
                    .eq(WarehouseTransfer::getVersion, latest.getVersion())
                    .set(WarehouseTransfer::getTargetWarehouseId, request.getTargetWarehouseId())
                    .set(WarehouseTransfer::getTransferQuantity, request.getTransferQuantity())
                    .set(WarehouseTransfer::getTransferReason, request.getTransferReason())
                    .set(WarehouseTransfer::getUpdateTime, LocalDateTime.now())
                    .set(WarehouseTransfer::getVersion, latest.getVersion() + 1);
            int updated = warehouseTransferMapper.update(null, updateWrapper);
            if (updated > 0) break;
            if (attempt == maxRetries - 1) {
                throw new BusinessException(500, "更新调配单失败，可能已被他人修改");
            }
        }
        // ======================================
        log.info("编辑调配单成功，调配单号: {}, 新数量: {}, 新目标仓库: {}",
                transfer.getTransferNo(), request.getTransferQuantity(), request.getTargetWarehouseId());
        return true;
    }
    @Override
    public WarehouseTransferVO getTransferDetail(Long transferId) {
        // 1. 查询调配单实体
        WarehouseTransfer transfer = warehouseTransferMapper.selectById(transferId);
        if (transfer == null || transfer.getIsDeleted() == 1) {
            throw new BusinessException(404, "调配单不存在");
        }

        // 2. 转换为VO
        WarehouseTransferVO vo = convertToTransferVO(transfer);

        // 3. 填充关联信息
        // 药品信息
        Drug drug = drugMapper.selectById(transfer.getDrugId());
        if (drug != null) {
            vo.setDrugName(drug.getName());
            vo.setDrugCode(drug.getDrugCode());
        }

        // 源仓库信息
        Warehouse sourceWarehouse = this.getById(transfer.getSourceWarehouseId());
        if (sourceWarehouse != null) {
            vo.setSourceWarehouseName(sourceWarehouse.getWarehouseName());
        }

        // 目标仓库信息
        Warehouse targetWarehouse = this.getById(transfer.getTargetWarehouseId());
        if (targetWarehouse != null) {
            vo.setTargetWarehouseName(targetWarehouse.getWarehouseName());
        }

        // 批次号
        if (transfer.getBatchId() != null) {
            DrugBatch batch = drugBatchMapper.selectById(transfer.getBatchId());
            if (batch != null) {
                vo.setBatchNumber(batch.getBatchNumber());
            }
        }

        return vo;
    }
    @Override
    public List<Map<String, Object>> analyzeStockDifferences() {
        log.info("【分析库存差异】开始");

        try {
            List<Map<String, Object>> differences = warehouseMapper.analyzeStockDifferences();

            if (differences == null || differences.isEmpty()) {
                log.info("【未发现库存差异】");
                return new ArrayList<>();
            }

            // 计算统计信息
            int totalDifferences = differences.size();
            int missingWarehouseRecords = 0;
            int missingBatchRecords = 0;
            BigDecimal totalValueDifference = BigDecimal.ZERO;

            for (Map<String, Object> diff : differences) {
                String status = (String) diff.get("status");
                BigDecimal valueDiff = (BigDecimal) diff.get("value_difference");

                if ("仓库记录缺失".equals(status)) {
                    missingWarehouseRecords++;
                } else if ("批次记录缺失".equals(status)) {
                    missingBatchRecords++;
                }

                if (valueDiff != null) {
                    totalValueDifference = totalValueDifference.add(valueDiff);
                }
            }

            // 添加统计信息
            Map<String, Object> summary = new HashMap<>();
            summary.put("total_differences", totalDifferences);
            summary.put("missing_warehouse_records", missingWarehouseRecords);
            summary.put("missing_batch_records", missingBatchRecords);
            summary.put("total_value_difference", totalValueDifference);
            summary.put("analysis_time", LocalDateTime.now());

            log.info("【分析完成】发现 {} 个差异，其中仓库记录缺失 {} 个，批次记录缺失 {} 个，总价值差异: {}",
                    totalDifferences, missingWarehouseRecords, missingBatchRecords, totalValueDifference);

            return differences;

        } catch (Exception e) {
            log.error("【分析库存差异失败】错误: {}", e.getMessage(), e);
            throw new BusinessException(500, "分析库存差异失败: " + e.getMessage());
        }
    }
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean adjustStockFromBatchChange(Long warehouseId, Long drugId, Long batchId, Integer quantityChange) {
        log.info("根据批次变化调整仓库库存，仓库ID: {}, 药品ID: {}, 批次ID: {}, 数量变化: {}",
                warehouseId, drugId, batchId, quantityChange);

        try {
            WarehouseDrugStock stock = warehouseDrugStockMapper.selectOne(
                    new LambdaQueryWrapper<WarehouseDrugStock>()
                            .eq(WarehouseDrugStock::getWarehouseId, warehouseId)
                            .eq(WarehouseDrugStock::getDrugId, drugId));

            if (stock == null) {
                // 如果不存在，创建新记录
                stock = new WarehouseDrugStock();
                stock.setWarehouseId(warehouseId);
                stock.setDrugId(drugId);
                stock.setStockQuantity(Math.max(0, quantityChange));

                // 获取药品信息
                Drug drug = drugMapper.selectById(drugId);
                if (drug != null) {
                    stock.setSafetyStock(drug.getSafetyStock());
                    stock.setMaxStock(drug.getMaxStock());
                    if (drug.getUnitPrice() != null) {
                        stock.setStockValue(drug.getUnitPrice().multiply(BigDecimal.valueOf(Math.max(0, quantityChange))));
                    }
                }
                warehouseDrugStockMapper.insert(stock);
            } else {
                // 2. 更新现有记录 - 使用原子操作避免版本问题
                int newStockQuantity = stock.getStockQuantity() + quantityChange;
                if (newStockQuantity < 0) {
                    log.warn("库存数量不能为负数，仓库ID: {}, 药品ID: {}, 当前库存: {}, 变化量: {}",
                            warehouseId, drugId, stock.getStockQuantity(), quantityChange);
                    return false;
                }

                // ========== 乐观锁重试更新仓库药品库存 ==========
                int maxRetries = 3;
                boolean updated = false;
                for (int attempt = 0; attempt < maxRetries; attempt++) {
                    WarehouseDrugStock latestStock = warehouseDrugStockMapper.selectById(stock.getId());
                    if (latestStock == null) break;
                    LambdaUpdateWrapper<WarehouseDrugStock> updateWrapper = new LambdaUpdateWrapper<>();
                    updateWrapper.eq(WarehouseDrugStock::getId, latestStock.getId())
                            .eq(WarehouseDrugStock::getVersion, latestStock.getVersion())
                            .set(WarehouseDrugStock::getStockQuantity, newStockQuantity);
                    // 计算新的库存价值
                    Drug drug = drugMapper.selectById(drugId);
                    if (drug != null && drug.getUnitPrice() != null) {
                        updateWrapper.set(WarehouseDrugStock::getStockValue,
                                drug.getUnitPrice().multiply(BigDecimal.valueOf(newStockQuantity)));
                    }
                    int rows = warehouseDrugStockMapper.update(null, updateWrapper);
                    if (rows > 0) {
                        updated = true;
                        break;
                    }
                    if (attempt == maxRetries - 1) {
                        log.warn("版本冲突或更新失败，仓库ID: {}, 药品ID: {}, 批次ID: {}",
                                warehouseId, drugId, batchId);
                    }
                }
                if (!updated) return false;
                // ===============================================
            }

            // 原子更新仓库总库存
            LambdaUpdateWrapper<Warehouse> warehouseWrapper = new LambdaUpdateWrapper<>();
            warehouseWrapper.eq(Warehouse::getId, warehouseId)
                    .eq(Warehouse::getIsDeleted, 0)
                    .setSql("current_quantity = current_quantity + " + quantityChange);
            int warehouseUpdated = warehouseMapper.update(null, warehouseWrapper);
            if (warehouseUpdated > 0) {
                log.info("仓库库存调整成功，仓库ID: {}, 药品ID: {}, 变动量: {}", warehouseId, drugId, quantityChange);
                return true;
            } else {
                log.warn("更新仓库总库存失败，仓库ID: {}, 药品ID: {}", warehouseId, drugId);
                return false;
            }
        } catch (Exception e) {
            log.error("调整仓库库存失败，仓库ID: {}, 药品ID: {}, 错误: {}", warehouseId, drugId, e.getMessage());
            return false;
        }
    }
    // 转换为库存VO
    private WarehouseDrugStockVO convertToStockVO(WarehouseDrugStock stock) {
        if (stock == null) return null;

        WarehouseDrugStockVO vo = new WarehouseDrugStockVO();
        vo.setId(stock.getId());
        vo.setWarehouseId(stock.getWarehouseId());
        vo.setDrugId(stock.getDrugId());
        vo.setStockQuantity(stock.getStockQuantity());
        vo.setSafetyStock(stock.getSafetyStock());
        vo.setMaxStock(stock.getMaxStock());
        vo.setStockValue(stock.getStockValue());
        vo.setVersion(stock.getVersion());
        vo.setCreateTime(stock.getCreateTime());
        vo.setUpdateTime(stock.getUpdateTime());

        return vo;
    }

    // 转换为调配VO
    private WarehouseTransferVO convertToTransferVO(WarehouseTransfer transfer) {
        if (transfer == null) return null;

        WarehouseTransferVO vo = new WarehouseTransferVO();
        vo.setId(transfer.getId());
        vo.setTransferNo(transfer.getTransferNo());
        vo.setSourceWarehouseId(transfer.getSourceWarehouseId());
        vo.setTargetWarehouseId(transfer.getTargetWarehouseId());
        vo.setDrugId(transfer.getDrugId());
        vo.setBatchId(transfer.getBatchId());
        vo.setTransferQuantity(transfer.getTransferQuantity());
        vo.setTransferReason(transfer.getTransferReason());
        vo.setTransferStatus(transfer.getTransferStatus());
        vo.setOperatorId(transfer.getOperatorId());
        vo.setOperatorName(transfer.getOperatorName());
        vo.setCreateTime(transfer.getCreateTime());
        vo.setUpdateTime(transfer.getUpdateTime());

        return vo;
    }
    @Override
    public List<WarehouseDrugStock> getLowSafetyStockList() {
        // 查询所有库存低于安全库存的记录
        LambdaQueryWrapper<WarehouseDrugStock> wrapper = new LambdaQueryWrapper<>();
        wrapper.apply("stock_quantity < safety_stock");
        return warehouseDrugStockMapper.selectList(wrapper);
    }
    @Override
    public WarehouseTransferVO getTransferByNo(String transferNo) {
        if (transferNo == null || transferNo.trim().isEmpty()) {
            throw new BusinessException(400, "调配单号不能为空");
        }
        LambdaQueryWrapper<WarehouseTransfer> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(WarehouseTransfer::getTransferNo, transferNo)
                .eq(WarehouseTransfer::getIsDeleted, 0);
        WarehouseTransfer transfer = warehouseTransferMapper.selectOne(wrapper);
        if (transfer == null) {
            throw new BusinessException(404, "调配单不存在");
        }
        return convertToTransferVO(transfer);
    }
    @Override
    public List<Long> getAllNormalWarehouseIds() {
        LambdaQueryWrapper<Warehouse> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Warehouse::getStatus, 1); // 正常状态
        wrapper.eq(Warehouse::getIsDeleted, 0);
        return warehouseMapper.selectList(wrapper).stream()
                .map(Warehouse::getId)
                .collect(Collectors.toList());
    }
    @Override
    public List<WarehouseCapacityVO> getWarehouseCapacityList() {
        List<Warehouse> warehouses = warehouseMapper.selectList(
                new QueryWrapper<Warehouse>()
                        .eq("status", 1)
                        .eq("is_deleted", 0));
        List<WarehouseCapacityVO> result = new ArrayList<>();
        for (Warehouse w : warehouses) {
            WarehouseCapacityVO vo = new WarehouseCapacityVO();
            vo.setWarehouseId(w.getId());
            vo.setWarehouseName(w.getWarehouseName());
            vo.setCapacity(w.getCapacity());
            vo.setCurrentQuantity(w.getCurrentQuantity());
            double usageRate = (w.getCapacity() == null || w.getCapacity() == 0) ? 0 :
                    (double) w.getCurrentQuantity() / w.getCapacity() * 100;
            vo.setUsageRate(BigDecimal.valueOf(usageRate));

            if (usageRate >= 100) {
                vo.setUsageLevel("超容");
            } else if (usageRate >= 90) {
                vo.setUsageLevel("警戒");
            } else if (usageRate >= 80) {
                vo.setUsageLevel("注意");
            } else {
                vo.setUsageLevel("正常");
            }
            result.add(vo);
        }
        return result;
    }

    @Override
    public Double calculateAvgUsageRate() {
        List<WarehouseCapacityVO> list = getWarehouseCapacityList();
        if (list.isEmpty()) {
            return 0.0;
        }
        // 将每个 BigDecimal 转为 double 再求和
        double totalRate = list.stream()
                .mapToDouble(vo -> vo.getUsageRate().doubleValue())
                .sum();
        return totalRate / list.size();
    }

    @Override
    public List<DrugStockLowVO> getLowStockDrugs(int limit) {
        return warehouseDrugStockMapper.selectLowStockDrugs(limit);
    }


    @Override
    public List<TransferSuggestionVO> getTransferSuggestions() {
        // 查询所有库存低于安全库存的仓库药品记录
        LambdaQueryWrapper<WarehouseDrugStock> lowWrapper = new LambdaQueryWrapper<>();
        lowWrapper.apply("stock_quantity < safety_stock");
        List<WarehouseDrugStock> lowStocks = warehouseDrugStockMapper.selectList(lowWrapper);
        if (lowStocks.isEmpty()) return Collections.emptyList();

        List<TransferSuggestionVO> suggestions = new ArrayList<>();
        for (WarehouseDrugStock low : lowStocks) {
            Long drugId = low.getDrugId();
            Long targetWarehouseId = low.getWarehouseId();      // 缺货仓库
            int deficit = low.getSafetyStock() - low.getStockQuantity();

            // 查找其他仓库中库存超过安全库存的富余仓库
            LambdaQueryWrapper<WarehouseDrugStock> surplusWrapper = new LambdaQueryWrapper<>();
            surplusWrapper.eq(WarehouseDrugStock::getDrugId, drugId)
                    .ne(WarehouseDrugStock::getWarehouseId, targetWarehouseId)
                    .apply("stock_quantity > safety_stock");
            List<WarehouseDrugStock> surplusStocks = warehouseDrugStockMapper.selectList(surplusWrapper);
            if (surplusStocks.isEmpty()) continue;

            // 按富余量排序，取最充足的仓库作为源仓库
            surplusStocks.sort((a, b) -> {
                int surplusA = a.getStockQuantity() - a.getSafetyStock();
                int surplusB = b.getStockQuantity() - b.getSafetyStock();
                return Integer.compare(surplusB, surplusA);
            });
            WarehouseDrugStock best = surplusStocks.get(0);
            int available = best.getStockQuantity() - best.getSafetyStock();
            int transferQty = Math.min(deficit, available);

            TransferSuggestionVO vo = new TransferSuggestionVO();
            vo.setDrugId(drugId);
            vo.setDrugName(drugMapper.selectById(drugId).getName());
            vo.setSourceWarehouseId(best.getWarehouseId());      // 源仓库 = 富余仓库
            vo.setSourceWarehouseName(warehouseMapper.selectById(best.getWarehouseId()).getWarehouseName());
            vo.setTargetWarehouseId(targetWarehouseId);          // 目标仓库 = 缺货仓库
            vo.setTargetWarehouseName(warehouseMapper.selectById(targetWarehouseId).getWarehouseName());
            vo.setTransferQuantity(transferQty);
            vo.setDeficit(deficit);
            vo.setAvailableStock(best.getStockQuantity());       // 目标仓库的当前库存（富余仓库）
            suggestions.add(vo);
        }
        return suggestions;
    }
}