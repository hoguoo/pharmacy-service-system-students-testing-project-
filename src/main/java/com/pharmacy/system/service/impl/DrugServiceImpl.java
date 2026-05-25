package com.pharmacy.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.pharmacy.system.common.BusinessException;

import com.pharmacy.system.common.utils.TransactionUtils;
import com.pharmacy.system.entity.*;
import com.pharmacy.system.entity.dto.DrugBatchDTO;
import com.pharmacy.system.mapper.DrugBatchMapper;
import com.pharmacy.system.mapper.DrugMapper;
import com.pharmacy.system.mapper.DrugWarningMapper;
import com.pharmacy.system.mapper.WarehouseDrugStockMapper;
import com.pharmacy.system.service.DrugChangeLogService;
import com.pharmacy.system.service.DrugService;
import com.pharmacy.system.service.DrugWarningService;
import com.pharmacy.system.service.WarningAsyncService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import com.pharmacy.system.entity.Drug;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
@Slf4j
public class DrugServiceImpl extends ServiceImpl<DrugMapper, Drug> implements DrugService {

    @Resource
    private DrugMapper drugMapper;

    @Resource
    private DrugWarningMapper drugWarningMapper;

    @Resource
    private DrugBatchServiceImpl drugBatchService;

    @Resource
    private DrugWarningService drugWarningService;

    @Resource
    private DrugChangeLogService drugChangeLogService;
    @Autowired
    private WarehouseDrugStockMapper warehouseDrugStockMapper;
    @Resource
    private  DrugBatchMapper drugBatchMapper;
    @Resource
    private WarningAsyncService warningAsyncService;

    @Override
    public boolean isDrugCodeExists(String drugCode) {
        LambdaQueryWrapper<Drug> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(Drug::getDrugCode, drugCode)
                .eq(Drug::getIsDeleted, 0);
        return this.count(queryWrapper) > 0;
    }
    private Drug getDrugByIdIncludeDeleted(Long id) {
        return drugMapper.selectByIdIncludeDeleted(id);
    }

    @Override
    public Drug getDrugById(Long id) {
        // 使用MyBatis Plus的默认查询，会自动加上 is_deleted=0 的条件
        return drugMapper.selectById(id);
    }

    @Override
    public boolean checkDrugExists(Long id) {
        Drug drug = drugMapper.selectByIdIncludeDeleted(id);
        return drug != null && drug.getIsDeleted() == 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateStockById(Long id, Integer newStockQuantity, Long batchId, Long warehouseId) {
        log.info("【更新库存开始】药品ID: {}, 新库存: {}, 批次ID: {}", id, newStockQuantity, batchId);

        Drug drug = drugMapper.selectByIdIncludeDeleted(id);
        if (drug == null || drug.getIsDeleted() == 1) {
            throw new BusinessException(404, "药品ID=" + id + "不存在或已删除");
        }

        final Integer oldStockQuantity = drug.getStockQuantity() != null ? drug.getStockQuantity() : 0;
        final int movementQty = newStockQuantity - oldStockQuantity;

        if (movementQty == 0) {
            log.info("【库存无变化】药品ID: {}, 库存保持不变: {}", id, oldStockQuantity);
            return true;
        }
        if (newStockQuantity < 0) {
            throw new BusinessException(400, "药品ID=" + id + "库存不能为负数");
        }

        // ========== 预警准备：计算操作前的仓库库存（如果有仓库ID） ==========
        final int oldWarehouseStock;
        if (warehouseId != null) {
            oldWarehouseStock = drugBatchMapper.selectList(
                    new LambdaQueryWrapper<DrugBatch>()
                            .eq(DrugBatch::getDrugId, id)
                            .eq(DrugBatch::getWarehouseId, warehouseId)
                            .eq(DrugBatch::getIsDeleted, 0)
                            .eq(DrugBatch::getStatus, 1)
            ).stream().mapToInt(DrugBatch::getStockQuantity).sum();
        } else {
            oldWarehouseStock = 0;  // 无仓库时不使用，仅占位
        }
        // ===================================================================

        // 乐观锁重试更新药品总库存（原逻辑保持）
        int maxRetries = 3;
        for (int attempt = 0; attempt < maxRetries; attempt++) {
            Drug existDrug = getDrugById(id);
            if (existDrug == null || existDrug.getIsDeleted() == 1) {
                throw new BusinessException(404, "药品ID=" + id + "不存在或已删除");
            }

            LambdaUpdateWrapper<Drug> updateWrapper = new LambdaUpdateWrapper<>();
            updateWrapper.eq(Drug::getId, id)
                    .eq(Drug::getIsDeleted, 0)
                    .eq(Drug::getVersion, existDrug.getVersion())
                    .set(Drug::getStockQuantity, newStockQuantity)
                    .set(Drug::getVersion, existDrug.getVersion() + 1);

            boolean updateSuccess = drugMapper.update(null, updateWrapper) > 0;
            if (!updateSuccess) {
                Drug freshCheck = getDrugById(id);
                if (freshCheck != null && !freshCheck.getVersion().equals(existDrug.getVersion())) {
                    if (attempt == maxRetries - 1) {
                        throw new BusinessException(500, "更新库存失败，版本冲突");
                    }
                    continue;
                } else {
                    throw new BusinessException(500, "更新库存失败");
                }
            }
            break;
        }

        // 记录库存变动（原逻辑保持）
        if (movementQty != 0) {
            String movementType = movementQty > 0 ? "IN" : "OUT";
            String reason = "手动调整库存";
            String remark = String.format("药品[%s]库存从 %d 调整到 %d，变动数量: %d",
                    drug.getName(), oldStockQuantity, newStockQuantity, movementQty);

            DrugBatch selectedBatch = null;
            if (batchId != null) {
                selectedBatch = drugBatchService.getById(batchId);
                if (selectedBatch == null) throw new BusinessException(404, "批次ID=" + batchId + "不存在");
            } else if (movementQty < 0) {
                DrugBatchDTO batchDTO = drugBatchService.selectAvailableBatchForDrug(id, warehouseId, Math.abs(movementQty));
                if (batchDTO != null) selectedBatch = convertDTOToBatch(batchDTO);
            } else {
                if (drug.getCurrentBatchId() != null) {
                    selectedBatch = drugBatchService.getById(drug.getCurrentBatchId());
                }
            }

            if (selectedBatch != null) {
                drugBatchService.recordInventoryMovement(selectedBatch, movementType, Math.abs(movementQty), remark, null, null, reason);
            } else {
                drugBatchService.recordInventoryMovementWithoutBatch(drug, movementQty, oldStockQuantity, newStockQuantity);
            }
        }

        // ========== 事务提交后异步预警（替换原有同步预警） ==========
        TransactionUtils.afterCommit(() -> {
            warningAsyncService.triggerAsync(
                    id,
                    oldStockQuantity,
                    newStockQuantity,
                    warehouseId,
                    warehouseId != null ? oldWarehouseStock : null
            );
        });
        // =============================================================

        log.info("【更新库存完成】药品ID: {}, 新库存: {}", id, newStockQuantity);
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean restoreDeletedDrug(Long id) {
        // 1. 获取药品信息
        Drug existDrug = drugMapper.selectByIdIncludeDeleted(id);
        if (existDrug == null) {
            throw new BusinessException(404, "药品ID=" + id + "不存在");
        }

        // 2. 检查是否已经被逻辑删除
        if (existDrug.getIsDeleted() != 1) {
            throw new BusinessException(400, "药品ID=" + id + "未被逻辑删除，无需恢复");
        }

        // 3. 检查药品编码是否已被其他药品使用
        LambdaQueryWrapper<Drug> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Drug::getDrugCode, existDrug.getDrugCode())
                .eq(Drug::getIsDeleted, 0)
                .ne(Drug::getId, id); // 排除自身
        long count = this.count(wrapper);
        if (count > 0) {
            throw new BusinessException(400, "药品编码" + existDrug.getDrugCode() + "已被其他药品使用，无法恢复");
        }

        // 4. 恢复药品（调用XML中的SQL）
        boolean restored = drugMapper.restoreDrug(id) > 0;

        // 5. 记录逻辑恢复变动日志
        if (restored) {
            Drug afterRestore = this.getById(id);
            drugChangeLogService.logDrugRestoration(afterRestore, "恢复逻辑删除的药品");
            log.info("【药品逻辑恢复成功】药品ID: {}, 药品名称: {}", id, existDrug.getName());
        }

        return restored;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateDrug(Drug drug) {
        // 1. 获取更新前的药品信息
        Drug beforeDrug = getDrugById(drug.getId());
        if (beforeDrug == null ) {
            throw new BusinessException(404, "药品ID=" + drug.getId() + "不存在或已删除");
        }

        // 2. 检查药品编码唯一性（如果修改了编码）
        if (drug.getDrugCode() != null && !drug.getDrugCode().equals(beforeDrug.getDrugCode())) {
            if (isDrugCodeExists(drug.getDrugCode())) {
                throw new BusinessException(400, "药品编码" + drug.getDrugCode() + "已存在，请更换编码");
            }
        }

        // 3. 执行更新（带重试）
        boolean updated = false;
        int maxRetries = 3;
        for (int attempt = 0; attempt < maxRetries; attempt++) {
            try {
                // 每次重试前重新获取最新版本，保证乐观锁版本正确
                Drug existDrug = getDrugById(drug.getId());
                if (existDrug == null || existDrug.getIsDeleted() == 1) {
                    throw new BusinessException(404, "药品ID=" + drug.getId() + "不存在或已删除");
                }
                drug.setVersion(existDrug.getVersion());
                updated = this.updateById(drug);
                break; // 更新成功，跳出循环
            } catch (OptimisticLockingFailureException e) {
                if (attempt == maxRetries - 1) {
                    throw new BusinessException("药品信息已被他人修改，请刷新后重试");
                }
                // 版本冲突，继续重试
            }
        }

        // 4. 记录更新变动日志
        if (updated) {
            // 获取更新后的药品信息
            Drug afterDrug = this.getById(drug.getId());
            drugChangeLogService.logDrugUpdate(beforeDrug, afterDrug);
            log.info("【记录药品更新】药品ID: {}, 药品名称: {}", drug.getId(), drug.getName());
        }

        return updated;
    }
    private DrugBatch convertDTOToBatch(DrugBatchDTO dto) {
        if (dto == null) return null;

        DrugBatch batch = new DrugBatch();
        // 修正：应该是batch.setId，而不是dto.setId
        batch.setId(dto.getId());
        batch.setDrugId(dto.getDrugId());
        batch.setBatchNumber(dto.getBatchNumber());
        batch.setExpiryDate(dto.getExpiryDate());
        batch.setStockQuantity(dto.getStockQuantity());
        batch.setWarehouseId(dto.getWarehouseId());

        // 状态转换：Integer -> Byte
        if (dto.getStatus() != null) {
            batch.setStatus(dto.getStatus().byteValue());
        } else {
            // 如果dto的status为null，设置默认值
            batch.setStatus((byte)1);
            log.warn("DrugBatchDTO的status为null，批次ID: {}，已设为默认值1", dto.getId());
        }

        batch.setCreateTime(dto.getCreateTime());

        return batch;
    }
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateStockBatch(List<StockUpdateRequest> stockUpdates) {
        for (StockUpdateRequest request : stockUpdates) {
            // 1. 获取药品信息
            Drug drug = drugMapper.selectByIdIncludeDeleted(request.getDrugId());
            if (drug == null || drug.getIsDeleted() == 1) {
                throw new BusinessException(404, "药品ID=" + request.getDrugId() + "不存在或已删除");
            }

            // 2. 计算库存变化
            Integer oldStockQuantity = drug.getStockQuantity() != null ? drug.getStockQuantity() : 0;
            int movementQty = request.getStockQuantity() - oldStockQuantity;

            // 3. 业务逻辑校验
            if (request.getStockQuantity() < 0) {
                throw new BusinessException(400, "药品ID=" + request.getDrugId() + "库存不能为负数");
            }

            // ========== 新增：乐观锁重试 ==========
            boolean updateSuccess = false;
            int maxRetries = 3;
            for (int attempt = 0; attempt < maxRetries; attempt++) {
                // 每次重试前重新获取最新版本
                Drug existDrug = getDrugById(request.getDrugId());
                if (existDrug == null || existDrug.getIsDeleted() == 1) {
                    throw new BusinessException(404, "药品ID=" + request.getDrugId() + "不存在或已删除");
                }

                LambdaUpdateWrapper<Drug> updateWrapper = new LambdaUpdateWrapper<>();
                updateWrapper.eq(Drug::getId, request.getDrugId())
                        .eq(Drug::getIsDeleted, 0)
                        .eq(Drug::getVersion, existDrug.getVersion())   // 使用最新版本
                        .set(Drug::getStockQuantity, request.getStockQuantity())
                        .set(Drug::getVersion, existDrug.getVersion() + 1);
                //.set(Drug::getUpdateTime, LocalDateTime.now());

                updateSuccess = drugMapper.update(null, updateWrapper) > 0;
                if (updateSuccess) {
                    break; // 成功，跳出重试
                }

                // 检查是否版本冲突
                Drug freshCheck = getDrugById(request.getDrugId());
                if (freshCheck != null && !freshCheck.getVersion().equals(existDrug.getVersion())) {
                    if (attempt == maxRetries - 1) {
                        throw new BusinessException(400, "药品ID=" + request.getDrugId() + "库存更新失败，数据已被他人修改，请刷新后重试");
                    }
                    continue; // 重试
                } else {
                    throw new BusinessException(500, "药品ID=" + request.getDrugId() + "更新库存失败");
                }
            }
            // ========== 重试结束 ==========

            // 5. 记录库存变动
            if (updateSuccess && movementQty != 0) {
                // 尝试获取当前批次信息
                DrugBatch currentBatch = null;
                if (drug.getCurrentBatchId() != null) {
                    currentBatch = drugBatchService.getById(drug.getCurrentBatchId());
                }

                if (currentBatch != null) {
                    String movementType = movementQty > 0 ? "IN" : "OUT";
                    String reason = "批量调整库存";
                    String remark = String.format("药品[%s]库存从 %d 调整到 %d，变动数量: %d",
                            drug.getName(), oldStockQuantity, request.getStockQuantity(), movementQty);

                    drugBatchService.recordInventoryMovement(
                            currentBatch,
                            movementType,
                            Math.abs(movementQty),
                            remark,
                            null,
                            null,
                            reason
                    );
                } else {
                    drugBatchService.recordInventoryMovementWithoutBatch(drug, movementQty, oldStockQuantity, request.getStockQuantity());
                }
            }

            // 6. 库存预警检查
            if (updateSuccess) {
                try {
                    // 重新获取最新的药品信息
                    Drug updatedDrug = drugMapper.selectByIdIncludeDeleted(request.getDrugId());
                    if (updatedDrug != null) {
                        // 调用预警检查
                        drugWarningService.checkInventoryWarning(updatedDrug, oldStockQuantity, request.getStockQuantity());

                        log.info("【库存预警检查完成】药品ID: {}, 新库存: {}", request.getDrugId(), request.getStockQuantity());
                    }
                } catch (Exception e) {
                    log.error("【库存预警检查失败】药品ID: {}, 错误: {}", request.getDrugId(), e.getMessage());
                    // 预警失败不影响主业务，继续执行
                }
            }
        }
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteById(Long id) {
        // 1. 查出实体（带版本号）
        Drug existDrug = getDrugById(id);
        if (existDrug == null) {
            throw new BusinessException(404, "药品ID=" + id + "不存在或已删除");
        }

        // 2. 业务校验：有库存不能删除,状态为在库时不能删除
        if (existDrug.getStockQuantity() != null && existDrug.getStockQuantity() > 0
                && existDrug.getStatus() != 0) {   // status = 1 才禁止删除
            throw new BusinessException(400, "药品ID=" + id + "启用且有库存(" + existDrug.getStockQuantity() + ")，无法删除。请先停用或清空库存");
        }

        // 3. 标记为逻辑删除
        existDrug.setIsDeleted(1);
        existDrug.setStatus((byte) 0);
        // 4. 执行更新（乐观锁自动生效）
        boolean deleteSuccess;
        try {
            deleteSuccess = this.updateById(existDrug);
        } catch (OptimisticLockingFailureException e) {
            throw new BusinessException("药品信息已被他人修改，删除失败，请刷新后重试");
        }

        // 5. 关联删除预警记录（这里仍用 LambdaUpdateWrapper，因为预警记录与药品版本无关）
        if (deleteSuccess) {
            LambdaUpdateWrapper<DrugWarning> warningWrapper = new LambdaUpdateWrapper<>();
            warningWrapper.eq(DrugWarning::getDrugId, id)
                    .set(DrugWarning::getIsDeleted, (byte) 1);
            drugWarningMapper.update(null, warningWrapper);
            // 记录日志
            drugChangeLogService.logDrugLogicalDeletion(existDrug, "逻辑删除");
        }
        return deleteSuccess;
    }
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean physicalDeleteById(Long id, String reason) {
        Drug existDrug = drugMapper.selectByIdIncludeDeleted(id);
        if (existDrug == null) {
            throw new BusinessException(404, "药品ID=" + id + "不存在");
        }

        if (existDrug.getIsDeleted() == 1) {
            log.warn("药品ID={} 已被逻辑删除，执行物理删除", id);
        }
        // 记录是否已经被逻辑删除
        boolean alreadyLogicallyDeleted = existDrug.getIsDeleted() == 1;
        if (alreadyLogicallyDeleted) {
            log.warn("药品ID={} 已被逻辑删除，执行物理删除", id);
        }
        // 检查库存（物理删除也需要检查）
        if (existDrug.getStockQuantity() != null && existDrug.getStockQuantity() > 0
                && existDrug.getStatus() != 0) {
            throw new BusinessException(400, "药品ID=" + id + "启用且有库存(" + existDrug.getStockQuantity() + ")，无法物理删除。请先停用或清空库存");
        }

        // 物理删除药品（直接从数据库删除）
        int deletedCount = drugMapper.physicalDeleteById(id);
        boolean deleteSuccess = deletedCount > 0;

        // 记录物理删除变动日志
        if (deleteSuccess) {
            // MyMetaObjectHandler会自动填充操作人信息
            drugChangeLogService.logDrugPhysicalDeletion(existDrug, reason);
        }

        return deleteSuccess;
    }

    @Override
    public IPage<Drug> pageQuery(Page<Drug> page, String name, Byte drugType, Byte prescriptionType,Byte status, Integer isDeleted, String sort) {
        LambdaQueryWrapper<Drug> wrapper = new LambdaQueryWrapper<>();
        // 是否删除筛选：默认只查未删除(isDeleted=0)，如果传入了 isDeleted 则按参数查
        if (isDeleted != null) {
            wrapper.eq(Drug::getIsDeleted, isDeleted);
        } else {
            wrapper.eq(Drug::getIsDeleted, 0);
        }
        // 状态筛选：传入才过滤
        if (status != null) {
            wrapper.eq(Drug::getStatus, status);
        }
        if (name != null && !name.isEmpty()) {
            wrapper.like(Drug::getName, name);
        }
        if (drugType != null) {
            wrapper.eq(Drug::getDrugType, drugType);
        }
        if (prescriptionType != null) {
            wrapper.eq(Drug::getPrescriptionType, prescriptionType);
        }

        // 排序逻辑
        String[] sortArr = sort.split(" ");
        String sortField = sortArr[0];
        String sortType = sortArr.length > 1 ? sortArr[1] : "desc";

        switch (sortField) {
            case "name":
                wrapper.orderBy(true, "asc".equalsIgnoreCase(sortType), Drug::getName);
                break;
            case "drugCode":
                wrapper.orderBy(true, "asc".equalsIgnoreCase(sortType), Drug::getDrugCode);
                break;
            case "stockQuantity":
                wrapper.orderBy(true, "asc".equalsIgnoreCase(sortType), Drug::getStockQuantity);
                break;
            case "unitPrice":
                wrapper.orderBy(true, "asc".equalsIgnoreCase(sortType), Drug::getUnitPrice);
                break;
            default:
                wrapper.orderByDesc(Drug::getCreateTime);
        }

        return drugMapper.selectPage(page, wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean addDrug(Drug drug) {
        // 自动生成药品编码

        drug.setDrugCode(generateDrugCode());


        // 药品编码唯一性校验
        if (isDrugCodeExists(drug.getDrugCode())) {
            throw new BusinessException(400, "药品编码" + drug.getDrugCode() + "已存在，请更换编码");
        }

        // 设置默认值
        if (drug.getManufacturer() == null || drug.getManufacturer().trim().isEmpty()) {
            drug.setManufacturer("未知厂家");
        }

        if (drug.getTradeName() == null || drug.getTradeName().trim().isEmpty()) {
            drug.setTradeName("");
        }

        // 自动填充字段
        //drug.setCreateTime(LocalDateTime.now());
        //drug.setUpdateTime(LocalDateTime.now());
        //drug.setIsDeleted(0);
        // 保存药品
        boolean saved = this.save(drug);

        // 记录新增日志
        if (saved) {
            drugChangeLogService.logDrugCreation(drug);
            log.info("【记录药品新增日志】药品ID: {}, 药品名称: {}", drug.getId(), drug.getName());
        }

        return saved;
    }
    /**
     * 生成唯一药品编码
     * 格式：DRUG + yyyyMMddHHmmss + 3位随机数
     * 示例：DRUG20260114153045123
     */
    private String generateDrugCode() {
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        int random = (int)(Math.random() * 1000);
        String code = "DRUG" + timestamp + String.format("%03d", random);
        // 确保唯一性（极低概率冲突，可加循环重试）
        while (isDrugCodeExists(code)) {
            random = (int)(Math.random() * 1000);
            code = "DRUG" + timestamp + String.format("%03d", random);
        }
        return code;
    }
    @Override
    public BigDecimal calculateTotalStockValue() {
        // 使用自定义Mapper方法查询总和
        return drugMapper.selectTotalStockValue();
    }
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean addDrugBatch(List<Drug> drugs) {
        for (Drug drug : drugs) {
            // 对每个药品进行校验
            if (isDrugCodeExists(drug.getDrugCode())) {
                throw new BusinessException(400, "药品编码" + drug.getDrugCode() + "已存在，请更换编码");
            }

            //drug.setCreateTime(LocalDateTime.now());
            //drug.setUpdateTime(LocalDateTime.now());
            //drug.setIsDeleted(0);
        }
        boolean saved = this.saveBatch(drugs);

        // 记录批量新增日志
        if (saved) {
            for (Drug drug : drugs) {
                drugChangeLogService.logDrugCreation(drug);
                log.info("【批量记录药品新增日志】药品ID: {}, 药品名称: {}", drug.getId(), drug.getName());
            }
        }

        return saved;
}}