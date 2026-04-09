package com.pharmacy.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.pharmacy.system.common.BusinessException;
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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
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
        // 检查仓库编码是否重复（排除自身）
        if (checkWarehouseCodeExists(warehouse.getWarehouseCode(), warehouse.getId())) {
            throw new BusinessException(400, "仓库编码已存在");
        }

        // 检查仓库是否存在
        Warehouse existing = this.getById(warehouse.getId());
        if (existing == null) {
            throw new BusinessException(404, "仓库不存在");
        }

        // 如果仓库正在使用中，不能停用
        if (warehouse.getStatus() != null && warehouse.getStatus() == 3 && existing.getCurrentQuantity() > 0) {
            throw new BusinessException(400, "仓库仍有库存，无法停用");
        }

        return this.updateById(warehouse);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteWarehouse(Long id) {
        Warehouse warehouse = this.getById(id);
        if (warehouse == null) {
            throw new BusinessException(404, "仓库不存在");
        }

        // 检查仓库是否有库存
        if (warehouse.getCurrentQuantity() > 0) {
            throw new BusinessException(400, "仓库仍有库存，无法删除");
        }

        // 检查是否有药品关联此仓库
        LambdaQueryWrapper<WarehouseDrugStock> stockWrapper = new LambdaQueryWrapper<>();
        stockWrapper.eq(WarehouseDrugStock::getWarehouseId, id);
        Long stockCount = warehouseDrugStockMapper.selectCount(stockWrapper);
        if (stockCount > 0) {
            throw new BusinessException(400, "仓库仍有药品库存记录，无法删除");
        }

        // 逻辑删除
        warehouse.setIsDeleted(1);
        return this.updateById(warehouse);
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
        // 验证仓库存在
        Warehouse warehouse = this.getById(request.getWarehouseId());
        if (warehouse == null || warehouse.getIsDeleted() == 1) {
            throw new BusinessException(404, "仓库不存在或已删除");
        }

        // 验证药品存在
        Drug drug = drugMapper.selectById(request.getDrugId());
        if (drug == null || drug.getIsDeleted() == 1) {
            throw new BusinessException(404, "药品不存在或已删除");
        }

        // 获取或创建库存记录
        WarehouseDrugStock stock = warehouseDrugStockMapper.selectByWarehouseAndDrug(
                request.getWarehouseId(), request.getDrugId());

        Integer oldQuantity = 0;
        if (stock == null) {
            // 创建新记录
            stock = new WarehouseDrugStock();
            stock.setWarehouseId(request.getWarehouseId());
            stock.setDrugId(request.getDrugId());
            stock.setSafetyStock(drug.getSafetyStock() != null ? drug.getSafetyStock() : 0);
            stock.setStockValue(BigDecimal.ZERO);
            stock.setVersion(0);

            // 插入新记录
            warehouseDrugStockMapper.insert(stock);
            stock = warehouseDrugStockMapper.selectById(stock.getId()); // 重新获取以获取完整数据
        } else {
            oldQuantity = stock.getStockQuantity();
        }

        // 计算新数量
        Integer newQuantity;
        if (Boolean.TRUE.equals(request.getIsIncrement())) {
            newQuantity = stock.getStockQuantity() + request.getStockQuantity();
            if (newQuantity < 0) {
                throw new BusinessException(400, "库存数量不能为负数");
            }
        } else {
            newQuantity = request.getStockQuantity();
        }

        // 检查最大库存限制
        if (stock.getMaxStock() != null && newQuantity > stock.getMaxStock()) {
            throw new BusinessException(400, "库存数量超过最大库存限制: " + stock.getMaxStock());
        }

        // 计算数量变化
        Integer quantityChange = newQuantity - stock.getStockQuantity();

        // 检查仓库容量
        if (quantityChange > 0) {
            int result = warehouseMapper.checkWarehouseCapacity(request.getWarehouseId(), quantityChange);
            if (result <= 0) {
                throw new BusinessException(400, "仓库容量不足，无法增加库存");
            }
        }

        // 计算新的库存价值
        BigDecimal newStockValue = drug.getUnitPrice() != null ?
                drug.getUnitPrice().multiply(BigDecimal.valueOf(newQuantity)) : BigDecimal.ZERO;

        // 更新库存记录
        int updateResult = warehouseDrugStockMapper.updateStockQuantity(
                stock.getId(), newQuantity, stock.getVersion(), stock.getVersion() + 1);

        if (updateResult == 0) {
            throw new BusinessException(400, "库存更新失败，可能已被其他用户修改");
        }

        // 更新仓库当前库存数量
        if (quantityChange != 0) {
            warehouseMapper.updateCurrentQuantity(request.getWarehouseId(), quantityChange);
        }

        // 更新库存价值
        stock.setStockValue(newStockValue);
        warehouseDrugStockMapper.updateById(stock);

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
        WarehouseTransfer transfer = warehouseTransferMapper.selectById(transferId);
        if (transfer == null || transfer.getIsDeleted() == 1) {
            throw new BusinessException(404, "调配记录不存在或已删除");
        }

        if (transfer.getTransferStatus() != 1) {
            throw new BusinessException(400, "只有待执行的调配单可以执行");
        }

        // 更新状态为执行中
        int updateResult = warehouseTransferMapper.updateTransferStatus(
                transferId, (byte) 1, (byte) 2);

        if (updateResult == 0) {
            throw new BusinessException(400, "更新调配状态失败");
        }

        log.info("开始执行仓库调配，调配单号: {}", transfer.getTransferNo());

        return true;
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
            // 1. 获取药品信息
            Drug drug = drugMapper.selectById(transfer.getDrugId());
            if (drug == null) {
                throw new BusinessException(404, "药品不存在");
            }

            // ========== 2. 获取源仓库有效批次（按效期升序） ==========
            LambdaQueryWrapper<DrugBatch> batchWrapper = new LambdaQueryWrapper<>();
            batchWrapper.eq(DrugBatch::getDrugId, transfer.getDrugId())
                    .eq(DrugBatch::getWarehouseId, transfer.getSourceWarehouseId())
                    .eq(DrugBatch::getIsDeleted, 0)
                    .eq(DrugBatch::getStatus, 1)      // 在库状态
                    .gt(DrugBatch::getStockQuantity, 0)
                    .orderByAsc(DrugBatch::getExpiryDate); // 近效期优先
            List<DrugBatch> batches = drugBatchMapper.selectList(batchWrapper);
            if (batches.isEmpty()) {
                throw new BusinessException(400, "源仓库没有可用批次");
            }

            // 3. 验证总库存是否足够（考虑锁定数量，但锁定已在创建时完成，此处二次确认）
            int totalStock = batches.stream().mapToInt(DrugBatch::getStockQuantity).sum();
            if (totalStock < transfer.getTransferQuantity()) {
                throw new BusinessException(400, String.format("批次总库存不足，需要%d，总库存%d",
                        transfer.getTransferQuantity(), totalStock));
            }

            // ========== 4. 依次扣减源批次库存，并记录每个批次的扣减数量 ==========
            int remaining = transfer.getTransferQuantity();
            Map<Long, Integer> sourceDeductMap = new LinkedHashMap<>(); // 源批次ID -> 扣减数量
            List<DrugBatch> deductedBatches = new ArrayList<>();       // 扣减过的批次对象
            String transferNo = transfer.getTransferNo();

            for (DrugBatch batch : batches) {
                if (remaining <= 0) break;
                int deduct = Math.min(remaining, batch.getStockQuantity());
                // 调用 updateBatchStock 扣减源批次（使用乐观锁，并发安全）
                boolean success = drugBatchService.updateBatchStock(
                        batch.getId(),
                        -deduct,
                        null,
                        transferNo,
                        "仓库调配出库（多批次）"
                );
                if (!success) {
                    // 扣减失败，回滚已扣减的批次
                    for (Map.Entry<Long, Integer> entry : sourceDeductMap.entrySet()) {
                        drugBatchService.updateBatchStock(entry.getKey(), entry.getValue(), null, transferNo, "回滚");
                    }
                    throw new BusinessException(400, "批次扣减失败，请重试");
                }
                sourceDeductMap.put(batch.getId(), deduct);
                deductedBatches.add(batch);
                remaining -= deduct;
            }
            if (remaining > 0) {
                // 理论不会发生，回滚
                for (Map.Entry<Long, Integer> entry : sourceDeductMap.entrySet()) {
                    drugBatchService.updateBatchStock(entry.getKey(), entry.getValue(), null, transferNo, "回滚");
                }
                throw new BusinessException(400, "批次库存不足，无法完成调配");
            }

// ========== 5. 处理目标仓库：为每个源批次创建或增加对应批次 ==========
            for (DrugBatch sourceBatch : deductedBatches) {
                int deductQty = sourceDeductMap.get(sourceBatch.getId());
                DrugBatch newBatch = new DrugBatch();
                BeanUtils.copyProperties(sourceBatch, newBatch,
                        "id", "stockQuantity", "warehouseId", "version", "createTime", "updateTime");
                newBatch.setWarehouseId(transfer.getTargetWarehouseId());
                newBatch.setStockQuantity(deductQty);
                int affected = drugBatchMapper.insertOrUpdate(newBatch);
                if (affected == 0) {
                    // 失败回滚
                    for (Map.Entry<Long, Integer> entry : sourceDeductMap.entrySet()) {
                        drugBatchService.updateBatchStock(entry.getKey(), entry.getValue(), null, transferNo, "回滚");
                    }
                    throw new BusinessException(400, "目标仓库批次处理失败");
                }
            }
// ========== 目标仓库库存变动后的预警检查 ==========
            try {
                // 计算目标仓库该药品的总库存（所有批次之和）
                LambdaQueryWrapper<DrugBatch> targetBatchWrapper = new LambdaQueryWrapper<>();
                targetBatchWrapper.eq(DrugBatch::getDrugId, transfer.getDrugId())
                        .eq(DrugBatch::getWarehouseId, transfer.getTargetWarehouseId())
                        .eq(DrugBatch::getIsDeleted, 0);
                List<DrugBatch> targetBatches = drugBatchMapper.selectList(targetBatchWrapper);
                int newTargetStock = targetBatches.stream().mapToInt(DrugBatch::getStockQuantity).sum();
                int oldTargetStock = newTargetStock - transfer.getTransferQuantity(); // 调配前的目标仓库库存
                Drug updatedDrug = drugMapper.selectById(transfer.getDrugId());
                if (updatedDrug != null) {
                    drugWarningService.checkWarehouseLowStock(updatedDrug, transfer.getTargetWarehouseId(), oldTargetStock, newTargetStock);
                }
            } catch (Exception e) {
                log.error("目标仓库库存预警检查失败，调配单号: {}", transfer.getTransferNo(), e);
            }
            // ========== 6. 释放源仓库的锁定并扣减实际库存（原子操作） ==========
            int released = warehouseDrugStockMapper.completeTransferStock(
                    transfer.getSourceWarehouseId(),
                    transfer.getDrugId(),
                    transfer.getTransferQuantity()
            );
            if (released == 0) {
                // 释放失败，回滚批次操作
                for (Map.Entry<Long, Integer> entry : sourceDeductMap.entrySet()) {
                    drugBatchService.updateBatchStock(entry.getKey(), entry.getValue(), null, transferNo, "回滚");
                }
                throw new BusinessException(400, "释放仓库库存锁定失败，请重试");
            }

            // ========== 7. 更新调配单状态 ==========
            int updateResult = warehouseTransferMapper.updateTransferStatus(transferId, (byte) 2, (byte) 3);
            if (updateResult == 0) {
                throw new BusinessException(400, "更新调配状态失败");
            }

            // ========== 8. 预警检查（保持原有逻辑） ==========
            try {
                Drug updatedDrug = drugMapper.selectById(transfer.getDrugId());
                if (updatedDrug != null) {
                    drugWarningService.checkInventoryWarning(updatedDrug, updatedDrug.getStockQuantity(), updatedDrug.getStockQuantity());
                    drugWarningService.checkBatchExpiryWarning(transfer.getDrugId());
                    drugWarningService.checkWarehouseCapacityWarning();
                    drugWarningService.checkAndCreateConsistencyWarning(transfer.getDrugId());
                    drugWarningService.recheckWarnings(transfer.getDrugId());
                }
            } catch (Exception e) {
                log.error("调配后预警检查失败，调配单号: {}, 错误: {}", transfer.getTransferNo(), e.getMessage());
            }

            log.info("完成仓库调配（多批次），调配单号: {}, 使用批次数量: {}", transfer.getTransferNo(), sourceDeductMap.size());
            return true;

        } catch (Exception e) {
            // 发生异常，将状态回退到待执行
            warehouseTransferMapper.updateTransferStatus(transferId, (byte) 2, (byte) 1);
            log.error("调配完成失败，调配单号: {}, 错误: {}", transfer.getTransferNo(), e.getMessage());
            throw e;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean cancelTransfer(Long transferId, String reason) {
        WarehouseTransfer transfer = warehouseTransferMapper.selectById(transferId);
        if (transfer == null || transfer.getIsDeleted() == 1) {
            throw new BusinessException(404, "调配记录不存在或已删除");
        }

        // 只有待执行和执行中的调配单可以取消
        if (transfer.getTransferStatus() != 1 && transfer.getTransferStatus() != 2) {
            throw new BusinessException(400, "只有待执行和执行中的调配单可以取消");
        }
        // 释放锁定
        int unlocked = warehouseDrugStockMapper.unlockStock(
                transfer.getSourceWarehouseId(), transfer.getDrugId(), transfer.getTransferQuantity());
        if (unlocked == 0) {
            log.warn("释放锁定失败，调配单号: {}, 可能锁定已被释放", transfer.getTransferNo());
            // 这里不抛出异常，因为取消操作本身应该继续执行
        }
        // 更新状态为已取消
        int updateResult = warehouseTransferMapper.updateTransferStatus(
                transferId, transfer.getTransferStatus(), (byte) 4);

        if (updateResult == 0) {
            throw new BusinessException(400, "取消调配失败");
        }

        // 更新备注
        String newReason = (transfer.getTransferReason() != null ? transfer.getTransferReason() + "，" : "") +
                "取消原因：" + reason;
        LambdaUpdateWrapper<WarehouseTransfer> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.eq(WarehouseTransfer::getId, transferId)
                .set(WarehouseTransfer::getTransferReason, newReason)
                .set(WarehouseTransfer::getUpdateTime, LocalDateTime.now());
        warehouseTransferMapper.update(null, updateWrapper);

        log.info("取消仓库调配，调配单号: {}, 原因: {}", transfer.getTransferNo(), reason);
        return true;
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

            log.info("【刷新完成】仓库ID: {}, 药品ID: {}", warehouseId, drugId);
        } catch (Exception e) {
            log.error("【刷新失败】仓库ID: {}, 药品ID: {}, 错误: {}", warehouseId, drugId, e.getMessage(), e);
            throw new BusinessException(500, "刷新仓库库存失败: " + e.getMessage());
        }
    }
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateTransfer(Long transferId, WarehouseTransferUpdateRequest request) {
        // 1. 查询原调配单
        WarehouseTransfer transfer = warehouseTransferMapper.selectById(transferId);
        if (transfer == null || transfer.getIsDeleted() == 1) {
            throw new BusinessException(404, "调配单不存在");
        }

        // 2. 状态检查：只有待执行(1)的调配单可以编辑
        if (transfer.getTransferStatus() != 1) {
            throw new BusinessException(400, "只有待执行的调配单可以编辑");
        }

        // 3. 验证目标仓库是否存在且可用
        Warehouse targetWarehouse = this.getById(request.getTargetWarehouseId());
        if (targetWarehouse == null || targetWarehouse.getIsDeleted() == 1) {
            throw new BusinessException(404, "目标仓库不存在");
        }

// 4. 验证源仓库库存（排除当前调配单已锁定的数量）
        WarehouseDrugStock sourceStock = warehouseDrugStockMapper.selectByWarehouseAndDrug(
                transfer.getSourceWarehouseId(), transfer.getDrugId());
        if (sourceStock == null) {
            throw new BusinessException(400, "源仓库库存记录不存在");
        }

        Integer oldTransferQuantity = transfer.getTransferQuantity(); // 原调配单已锁定的数量
        int needExtra = request.getTransferQuantity() - oldTransferQuantity; // 额外需要的库存

        if (needExtra > 0) {
            // 计算可用库存（总库存 - 已锁定数量 + 当前调配单已占用的锁定数量）
            int availableStock = sourceStock.getStockQuantity() - (sourceStock.getLockedQuantity() - oldTransferQuantity);
            if (availableStock < needExtra) {
                throw new BusinessException(400, "源仓库库存不足，当前可用库存: " + availableStock + "，额外需要: " + needExtra);
            }
        }

        // 5. 验证目标仓库容量是否足够
        if (!checkCapacity(request.getTargetWarehouseId(), request.getTransferQuantity())) {
            throw new BusinessException(400, "目标仓库容量不足");
        }

        // 6. 更新调配单
        LambdaUpdateWrapper<WarehouseTransfer> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.eq(WarehouseTransfer::getId, transferId)
                .set(WarehouseTransfer::getTargetWarehouseId, request.getTargetWarehouseId())
                .set(WarehouseTransfer::getTransferQuantity, request.getTransferQuantity())
                .set(WarehouseTransfer::getTransferReason, request.getTransferReason())
                .set(WarehouseTransfer::getUpdateTime, LocalDateTime.now());

        int updated = warehouseTransferMapper.update(null, updateWrapper);
        if (updated == 0) {
            throw new BusinessException(500, "更新调配单失败");
        }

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

        boolean success = false;

        try {
            // 1. 查询仓库药品库存记录
            LambdaQueryWrapper<WarehouseDrugStock> wrapper = new LambdaQueryWrapper<>();
            wrapper.eq(WarehouseDrugStock::getWarehouseId, warehouseId)
                    .eq(WarehouseDrugStock::getDrugId, drugId);

            WarehouseDrugStock stock = warehouseDrugStockMapper.selectOne(wrapper);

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
                    if (drug.getUnitPrice() != null) {
                        stock.setStockValue(drug.getUnitPrice().multiply(
                                BigDecimal.valueOf(Math.max(0, quantityChange))));
                    }
                }

                warehouseDrugStockMapper.insert(stock);
                success = true;
            } else {
                // 2. 更新现有记录 - 使用原子操作避免版本问题
                int newStockQuantity = stock.getStockQuantity() + quantityChange;
                if (newStockQuantity < 0) {
                    log.warn("库存数量不能为负数，仓库ID: {}, 药品ID: {}, 当前库存: {}, 变化量: {}",
                            warehouseId, drugId, stock.getStockQuantity(), quantityChange);
                    return false;
                }

                // 原子更新库存数量
                LambdaUpdateWrapper<WarehouseDrugStock> updateWrapper = new LambdaUpdateWrapper<>();
                updateWrapper.eq(WarehouseDrugStock::getId, stock.getId())
                        .eq(WarehouseDrugStock::getVersion, stock.getVersion())
                        .set(WarehouseDrugStock::getStockQuantity, newStockQuantity);

                // 计算新的库存价值
                Drug drug = drugMapper.selectById(drugId);
                if (drug != null && drug.getUnitPrice() != null) {
                    BigDecimal newStockValue = drug.getUnitPrice()
                            .multiply(BigDecimal.valueOf(newStockQuantity));
                    updateWrapper.set(WarehouseDrugStock::getStockValue, newStockValue);
                }

                int updated = warehouseDrugStockMapper.update(null, updateWrapper);
                success = updated > 0;

                if (!success) {
                    log.warn("版本冲突或更新失败，仓库ID: {}, 药品ID: {}, 批次ID: {}",
                            warehouseId, drugId, batchId);
                }
            }

            // 3. 更新仓库总库存
            if (success) {
                LambdaUpdateWrapper<Warehouse> warehouseWrapper = new LambdaUpdateWrapper<>();
                warehouseWrapper.eq(Warehouse::getId, warehouseId)
                        .eq(Warehouse::getIsDeleted, 0)
                        .setSql("current_quantity = current_quantity + " + quantityChange);



                int warehouseUpdated = warehouseMapper.update(null, warehouseWrapper);
                success = warehouseUpdated > 0;

                if (success) {
                    log.info("仓库库存调整成功，仓库ID: {}, 药品ID: {}, 变动量: {}",
                            warehouseId, drugId, quantityChange);
                } else {
                    log.warn("更新仓库总库存失败，仓库ID: {}, 药品ID: {}", warehouseId, drugId);
                }
            }

        } catch (Exception e) {
            log.error("调整仓库库存失败，仓库ID: {}, 药品ID: {}, 错误: {}",
                    warehouseId, drugId, e.getMessage());
            success = false;
            // 这里可以选择抛出异常或返回false
        }

        return success;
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
            Long sourceWarehouseId = low.getWarehouseId();
            int deficit = low.getSafetyStock() - low.getStockQuantity();

            // 查找其他仓库中库存超过安全库存的富余仓库
            LambdaQueryWrapper<WarehouseDrugStock> surplusWrapper = new LambdaQueryWrapper<>();
            surplusWrapper.eq(WarehouseDrugStock::getDrugId, drugId)
                    .ne(WarehouseDrugStock::getWarehouseId, sourceWarehouseId)
                    .apply("stock_quantity > safety_stock");
            List<WarehouseDrugStock> surplusStocks = warehouseDrugStockMapper.selectList(surplusWrapper);
            if (surplusStocks.isEmpty()) continue;

            // 按富余量排序，取最充足的仓库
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
            Drug drug = drugMapper.selectById(drugId);
            if (drug != null) vo.setDrugName(drug.getName());
            vo.setSourceWarehouseId(sourceWarehouseId);
            Warehouse source = warehouseMapper.selectById(sourceWarehouseId);
            if (source != null) vo.setSourceWarehouseName(source.getWarehouseName());
            vo.setTargetWarehouseId(best.getWarehouseId());
            Warehouse target = warehouseMapper.selectById(best.getWarehouseId());
            if (target != null) vo.setTargetWarehouseName(target.getWarehouseName());
            vo.setTransferQuantity(transferQty);
            vo.setDeficit(deficit);
            suggestions.add(vo);
        }
        return suggestions;
    }
}