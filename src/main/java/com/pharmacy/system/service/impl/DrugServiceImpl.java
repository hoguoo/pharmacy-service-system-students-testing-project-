package com.pharmacy.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.pharmacy.system.common.BusinessException;

import com.pharmacy.system.entity.*;
import com.pharmacy.system.entity.dto.DrugBatchDTO;
import com.pharmacy.system.mapper.DrugMapper;
import com.pharmacy.system.mapper.DrugWarningMapper;
import com.pharmacy.system.service.DrugChangeLogService;
import com.pharmacy.system.service.DrugService;
import com.pharmacy.system.service.DrugWarningService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


import java.math.BigDecimal;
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
    public boolean updateStockById(Long id, Integer newStockQuantity, Long batchId,Long warehouseId) {
        log.info("【更新库存开始】药品ID: {}, 新库存: {}, 批次ID: {}", id, newStockQuantity, batchId);

        // 获取原有药品信息
        Drug drug = drugMapper.selectByIdIncludeDeleted(id);
        if (drug == null  || drug.getIsDeleted() == 1) {
            throw new BusinessException(404, "药品ID=" + id + "不存在或已删除");
        }

        Integer oldStockQuantity = drug.getStockQuantity() != null ? drug.getStockQuantity() : 0;
        int movementQty = newStockQuantity - oldStockQuantity;

        // 如果库存没有变化，直接返回成功
        if (movementQty == 0) {
            log.info("【库存无变化】药品ID: {}, 库存保持不变: {}", id, oldStockQuantity);
            return true;
        }

        // 业务逻辑校验：库存不能为负数
        if (newStockQuantity < 0) {
            throw new BusinessException(400, "药品ID=" + id + "库存不能为负数");
        }
        Drug existDrug = getDrugById(id);
        // 更新药品总库存
        LambdaUpdateWrapper<Drug> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.eq(Drug::getId, id)                // 条件：药品ID匹配
                .eq(Drug::getIsDeleted, 0)           // 条件：未删除
                .eq(Drug::getVersion, existDrug.getVersion()) // 乐观锁条件：版本号一致
                .set(Drug::getStockQuantity, newStockQuantity)  // 更新库存
                //.set(Drug::getUpdateTime, LocalDateTime.now())  // 更新时间
                .set(Drug::getVersion, existDrug.getVersion() + 1);  // 更新版本号

        boolean updateSuccess = drugMapper.update(null, updateWrapper) > 0;

        if (!updateSuccess) {
            throw new BusinessException(500, "更新库存失败");
        }

        // ========== 记录库存变动 ==========
        if (movementQty != 0) {
            log.info("【记录库存变动】药品ID: {}, 变动量: {}", id, movementQty);

            DrugBatch selectedBatch = null;
            String movementType = movementQty > 0 ? "IN" : "OUT";
            String reason = "手动调整库存";
            String remark = String.format("药品[%s]库存从 %d 调整到 %d，变动数量: %d",
                    drug.getName(), oldStockQuantity, newStockQuantity, movementQty);

            // 确定要操作的批次
            if (batchId != null) {
                // 使用指定的批次
                selectedBatch = drugBatchService.getById(batchId);
                if (selectedBatch == null) {
                    throw new BusinessException(404, "批次ID=" + batchId + "不存在");
                }
            } else if (movementQty < 0) {
                // 如果是减少库存，调用DrugBatchService中的方法选择批次
                DrugBatchDTO batchDTO = drugBatchService.selectAvailableBatchForDrug(id, warehouseId,Math.abs(movementQty));
                if (batchDTO != null) {
                    selectedBatch = convertDTOToBatch(batchDTO);
                }
            } else {
                // 增加库存时，使用当前批次（如果有）
                if (drug.getCurrentBatchId() != null) {
                    selectedBatch = drugBatchService.getById(drug.getCurrentBatchId());
                }
            }

            // 记录库存变动
            if (selectedBatch != null) {
                drugBatchService.recordInventoryMovement(
                        selectedBatch,
                        movementType,
                        Math.abs(movementQty),
                        remark,
                        null,
                        null,
                        reason
                );
                log.info("【记录库存变动成功】药品ID: {}, 批次ID: {}, 变动量: {}", id, selectedBatch.getId(), movementQty);
            } else {
                // 记录无批次的库存变动
                log.warn("【无批次记录库存变动】药品ID: {}, 变动量: {}", id, movementQty);
                drugBatchService.recordInventoryMovementWithoutBatch(drug, movementQty, oldStockQuantity, newStockQuantity);
            }
        }
        // ========== 在最后添加预警检查 ==========
        try {
            // 重新获取最新的药品信息
            Drug updatedDrug = drugMapper.selectByIdIncludeDeleted(id);
            if (updatedDrug != null) {
                // 检查库存预警
                drugWarningService.checkInventoryWarning(updatedDrug, oldStockQuantity, newStockQuantity);
                if (warehouseId != null) {
                    drugWarningService.checkWarehouseLowStock(drug, warehouseId, oldStockQuantity, newStockQuantity);
                }
                // 检查批次过期预警
                drugWarningService.checkBatchExpiryWarning(id);

                log.info("【预警检查完成】药品ID: {}, 旧库存: {}, 新库存: {}",
                        id, oldStockQuantity, newStockQuantity);
            }
        } catch (Exception e) {
            // 预警检查失败不影响主业务，只记录日志
            log.error("【预警检查异常】药品ID: {}, 错误: {}", id, e.getMessage());
        }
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
            drugChangeLogService.logDrugRestoration(existDrug, "恢复逻辑删除的药品");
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

        // 3. 执行更新
        boolean updated = this.updateById(drug);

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

            // 4. 更新库存
            LambdaUpdateWrapper<Drug> updateWrapper = new LambdaUpdateWrapper<>();
            updateWrapper.eq(Drug::getId, request.getDrugId())
                    .eq(Drug::getIsDeleted, 0)
                    .eq(Drug::getVersion, request.getVersion())  // 添加版本号检查
                    .set(Drug::getStockQuantity, request.getStockQuantity())
                    .set(Drug::getVersion, request.getVersion() + 1);  // 版本号+1
                    //.set(Drug::getUpdateTime, LocalDateTime.now());

            boolean updateSuccess = drugMapper.update(null, updateWrapper) > 0;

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
        Drug existDrug = getDrugById(id);
        if (existDrug == null ) {
            throw new BusinessException(404, "药品ID=" + id + "不存在或已删除");
        }

        // 检查库存
        if (existDrug.getStockQuantity() != null && existDrug.getStockQuantity() > 0) {
            throw new BusinessException(400, "药品ID=" + id + "仍有库存(" + existDrug.getStockQuantity() + ")，无法删除");
        }

        // 逻辑删除药品
        LambdaUpdateWrapper<Drug> drugWrapper = new LambdaUpdateWrapper<>();
        drugWrapper.eq(Drug::getId, id)
                .set(Drug::getIsDeleted, (byte) 1);
                //.set(Drug::getUpdateTime, LocalDateTime.now());
        boolean deleteDrugSuccess = drugMapper.update(null, drugWrapper) > 0;

        // 关联删除预警记录
        if (deleteDrugSuccess) {
            LambdaUpdateWrapper<DrugWarning> warningWrapper = new LambdaUpdateWrapper<>();
            warningWrapper.eq(DrugWarning::getDrugId, id)
                    .set(DrugWarning::getIsDeleted, (byte) 1);
            drugWarningMapper.update(null, warningWrapper);
        }
        // 记录逻辑删除变动日志
        if (deleteDrugSuccess) {
            // MyMetaObjectHandler会自动填充操作人信息
            drugChangeLogService.logDrugLogicalDeletion(existDrug, "逻辑删除");
        }
        return deleteDrugSuccess;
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
        if (existDrug.getStockQuantity() != null && existDrug.getStockQuantity() > 0) {
            throw new BusinessException(400, "药品ID=" + id + "仍有库存(" + existDrug.getStockQuantity() + ")，无法物理删除");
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
    public IPage<Drug> pageQuery(Page<Drug> page, String name, Byte drugType, Byte prescriptionType, String sort) {
        LambdaQueryWrapper<Drug> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Drug::getIsDeleted, 0)
                .eq(Drug::getStatus, 1);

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