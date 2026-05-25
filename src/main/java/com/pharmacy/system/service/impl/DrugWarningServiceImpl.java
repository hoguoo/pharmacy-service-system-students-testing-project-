package com.pharmacy.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.CollectionUtils;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.pharmacy.system.common.BusinessException;
import com.pharmacy.system.common.utils.SecurityUtil;
import com.pharmacy.system.entity.*;
import com.pharmacy.system.entity.dto.DrugWarningDTO;
import com.pharmacy.system.entity.query.DrugWarningQuery;
import com.pharmacy.system.entity.vo.WarningTypeCountVO;
import com.pharmacy.system.mapper.*;
import com.pharmacy.system.service.DrugWarningService;
import com.pharmacy.system.service.SysUserService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 药品预警服务实现类
 * 负责所有库存和批次相关的预警检查
 */
@Service
@Slf4j
public class DrugWarningServiceImpl extends ServiceImpl<DrugWarningMapper, DrugWarning> implements DrugWarningService {


    @Resource
    private DrugMapper drugMapper;

    @Resource
    private DrugWarningMapper drugWarningMapper;

    @Resource
    private DrugBatchMapper drugBatchMapper;

    @Resource
    private TransactionTemplate transactionTemplate;

    @Resource
    private SysUserService sysUserService;
    @Resource
    private WarehouseDrugStockMapper warehouseDrugStockMapper;


    @Resource
    private WarehouseMapper warehouseMapper;


    @Override
    @Transactional(rollbackFor = Exception.class)
    public void checkBatchExpiryWarning(Long drugId) {
        // 调用内部方法，确保事务生效
        checkBatchExpiryWarningInternal(drugId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void checkInventoryWarning(Drug drug, Integer oldStockQuantity, Integer newStockQuantity) {
        if (drug == null) {
            log.error("【库存预警检查】药品信息为空，无法进行预警检查");
            return;
        }
        if (drug.getStatus() == 0) {
            log.info("【库存预警检查】药品ID={} 已停用，跳过", drug.getId());
            return;
        }
        log.info("【库存预警检查开始】药品ID: {}, 药品名称: {}, 旧库存: {}, 新库存: {}",
                drug.getId(), drug.getName(), oldStockQuantity, newStockQuantity);

        // 1. 库存数量相关预警
        checkLowStockWarning(drug, oldStockQuantity, newStockQuantity);      // 库存不足预警
        checkOverstockWarning(drug, oldStockQuantity, newStockQuantity);     // 库存过高预警
        checkStockOutWarning(drug, oldStockQuantity, newStockQuantity);      // 缺货预警
        checkStockApproachSafetyWarning(drug, oldStockQuantity, newStockQuantity); // 接近安全库存预警
        checkStockBelowMinimumWarning(drug, oldStockQuantity, newStockQuantity);   // 低于最小库存预警

        // 2. 批次过期相关预警
        checkBatchExpiryWarning(drug.getId());

        log.info("【库存预警检查完成】药品ID: {}", drug.getId());
    }


    private void checkBatchExpiryWarningInternal(Long drugId) {
        if (drugId == null) {
            log.error("【批次过期预警检查】药品ID为空");
            return;
        }

        Drug drug = drugMapper.selectById(drugId);
        if (drug == null || drug.getIsDeleted() == 1 || drug.getStatus() == 0) {
            log.error("【批次过期预警检查】药品ID={}不存在或已删除", drugId);
            return;
        }

        // 获取该药品的所有有效批次（状态正常、未删除）
        LambdaQueryWrapper<DrugBatch> batchWrapper = new LambdaQueryWrapper<>();
        batchWrapper.eq(DrugBatch::getDrugId, drugId)
                .eq(DrugBatch::getIsDeleted, 0)
                .eq(DrugBatch::getStatus, 1); // 状态1为正常
        List<DrugBatch> batches = drugBatchMapper.selectList(batchWrapper);
        if (batches == null || batches.isEmpty()) {
            return;
        }

        LocalDate today = LocalDate.now();

        for (DrugBatch batch : batches) {
            if (batch.getExpiryDate() == null) {
                continue; // 没有有效期信息，跳过
            }

            LocalDate expiryDate = batch.getExpiryDate();
            long daysToExpiry = ChronoUnit.DAYS.between(today, expiryDate);

            // 1. 检查已过期批次（过期日期早于今天）
            if (expiryDate.isBefore(today)) {
                checkExpiredBatchWarning(drug, batch, Math.abs(daysToExpiry));
                // 更新批次状态为已过期（如果当前状态不是2或3）
                if (batch.getStatus() != null && (batch.getStatus() == 1 || batch.getStatus() == null)) {
                    // ========== 添加乐观锁重试 ==========
                    boolean updateSuccess = false;
                    int maxRetries = 3;
                    for (int attempt = 0; attempt < maxRetries; attempt++) {
                        DrugBatch latestBatch = drugBatchMapper.selectById(batch.getId());
                        if (latestBatch == null) break;
                        latestBatch.setStatus((byte) 4); // 4代表已过期
                        if (drugBatchMapper.updateById(latestBatch) > 0) {
                            updateSuccess = true;
                            log.info("【批次状态更新】批次ID: {}, 批次号: {}, 状态已更新为已过期", batch.getId(), batch.getBatchNumber());
                            break;
                        }
                        if (attempt == maxRetries - 1) {
                            log.error("【批次状态更新失败】批次ID: {} 乐观锁冲突，更新失败", batch.getId());
                        }
                    }
                    if (!updateSuccess) {
                        // 状态更新失败，不影响预警生成，仅记录日志
                        log.warn("【批次状态更新跳过】批次ID: {} 更新失败，继续检查", batch.getId());
                    }
                    // ====================================
                }
            }
            // 2. 检查即将过期批次（30天内过期）
            else if (daysToExpiry <= 30 && daysToExpiry > 0) {
                checkApproachingExpiryWarning(drug, batch, daysToExpiry);
            }
            // 3. 检查长期即将过期（90天内过期） - 较低优先级
            else if (daysToExpiry <= 90 && daysToExpiry > 30) {
                checkLongTermExpiryWarning(drug, batch, daysToExpiry);
            }
            // 4. 如果批次已恢复正常（过期时间延长），标记预警为已处理
            else if (daysToExpiry > 90) {
                markExpiryWarningsAsProcessed(batch.getId());
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void checkAllDrugsWarning() {
        log.info("【开始执行批量预警检查】");
        // 1. 清空所有未处理的预警（标记为已处理）
        LambdaUpdateWrapper<DrugWarning> clearWrapper = new LambdaUpdateWrapper<>();
        clearWrapper.eq(DrugWarning::getIsProcessed, 0)
                .eq(DrugWarning::getIsDeleted, 0)
                .set(DrugWarning::getIsProcessed, 1)
                .set(DrugWarning::getProcessedTime, LocalDateTime.now())
                .set(DrugWarning::getProcessRemark, "全量检查时自动清空");
        int cleared = drugWarningMapper.update(null, clearWrapper);
        log.info("【清空未处理预警】共清空 {} 条旧预警", cleared);
        // 获取所有未删除且状态正常的药品
        LambdaQueryWrapper<Drug> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Drug::getIsDeleted, 0)
                .eq(Drug::getStatus, 1);

        List<Drug> drugs = drugMapper.selectList(wrapper);

        if (drugs == null || drugs.isEmpty()) {
            log.info("【批量预警检查】没有找到有效药品");
            return;
        }

        int totalCount = drugs.size();
        int processedCount = 0;

        for (Drug drug : drugs) {
            try {
                Integer currentStock = drug.getStockQuantity() != null ? drug.getStockQuantity() : 0;
                checkInventoryWarning(drug, currentStock, currentStock);
                checkBatchExpiryWarningInternal(drug.getId());
                checkSingleDrugAndCreateWarning(drug);

                // ========== 新增：仓库级低库存预警 ==========
                // 查询该药品在所有仓库的库存记录
                List<WarehouseDrugStock> warehouseStocks = warehouseDrugStockMapper.selectList(
                        new LambdaQueryWrapper<WarehouseDrugStock>()
                                .eq(WarehouseDrugStock::getDrugId, drug.getId())
                );
                for (WarehouseDrugStock ws : warehouseStocks) {
                    Integer currentWarehouseStock = ws.getStockQuantity();
                    // 传入 oldStock = newStock = currentWarehouseStock，方法内部会处理持续低于的情况
                    checkWarehouseLowStock(drug, ws.getWarehouseId(), currentWarehouseStock, currentWarehouseStock);
                }
                // =========================================

                processedCount++;
            } catch (Exception e) {
                log.error("【批量预警检查异常】药品ID: {}, 药品名称: {}, 错误: {}",
                        drug.getId(), drug.getName(), e.getMessage());
            }
        }

        log.info("【批量预警检查完成】共检查{}个药品，成功处理{}个", totalCount, processedCount);
        try {
            checkWarehouseCapacityWarning();
        } catch (Exception e) {
            log.error("【仓库容量预警检查异常】错误: {}", e.getMessage());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void processWarning(Long warningId, String processRemark) {
        if (warningId == null) {
            throw new IllegalArgumentException("预警ID不能为空");
        }

        int maxRetries = 3;
        for (int attempt = 0; attempt < maxRetries; attempt++) {
            DrugWarning warning = drugWarningMapper.selectById(warningId);
            if (warning == null) {
                throw new IllegalArgumentException("预警ID=" + warningId + "不存在");
            }
            Long currentUserId = SecurityUtil.getCurrentUserId();
            String currentUsername = SecurityUtil.getCurrentUsername();
            warning.setIsProcessed((byte) 1);
            warning.setProcessedBy(currentUserId);
            warning.setProcessedTime(LocalDateTime.now());
            // 如果有处理备注，可以添加到备注中（需要扩展表结构或使用现有字段）
            // 这里假设有remark字段，如果没有可以使用warning_msg拼接
            if (processRemark != null && !processRemark.trim().isEmpty()) {
                String newMsg = warning.getWarningMsg() + " [处理备注：" + processRemark + "]";
                warning.setWarningMsg(newMsg);
            }
            if (currentUsername != null) {
                warning.setProcessRemark("处理人：" + currentUsername + "，处理时间：" +
                        LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
            }
            if (drugWarningMapper.updateById(warning) > 0) {
                log.info("【预警已处理】预警ID: {}, 药品ID: {}, 备注: {}",
                        warningId, warning.getDrugId(), processRemark);
                return;
            }
            // 乐观锁冲突检查
            DrugWarning fresh = drugWarningMapper.selectById(warningId);
            if (fresh != null && !fresh.getVersion().equals(warning.getVersion())) {
                if (attempt == maxRetries - 1) {
                    throw new BusinessException(400, "预警已被他人处理，请刷新后重试");
                }
                continue;
            }
            throw new BusinessException(500, "处理预警失败");
        }
    }

    /**
     * 检查库存不足预警（低于安全库存）
     */
    private void checkLowStockWarning(Drug drug, Integer oldStock, Integer newStock) {
        Integer safetyStock = drug.getSafetyStock();

        // 如果安全库存未设置或为0，则不检查
        if (safetyStock == null || safetyStock <= 0) {
            return;
        }

        boolean oldBelowSafety = oldStock <= safetyStock;
        boolean newBelowSafety = newStock <= safetyStock;

        // 场景1：从正常库存变为低于安全库存（触发预警）
        if (!oldBelowSafety && newBelowSafety) {
            createWarningRecord(drug, 1,
                    String.format("药品【%s（%s）】库存%d低于安全库存%d，请及时补货",
                            drug.getName(), drug.getDrugCode(), newStock, safetyStock));
            log.warn("【安全库存预警】药品{}库存低于安全库存，当前: {}，安全: {}",
                    drug.getName(), newStock, safetyStock);
        }
        // 场景2：从低于安全库存恢复到正常库存（解除预警）
        else if (oldBelowSafety && !newBelowSafety) {
            markWarningsAsProcessed(drug.getId(), 1);
            log.info("【安全库存恢复】药品{}库存已恢复到安全库存以上，当前: {}",
                    drug.getName(), newStock);
        }
        // 场景3：一直低于安全库存，但需要避免重复预警（每天只预警一次）
        else if (newBelowSafety && shouldTriggerDailyWarning(drug.getId(), 1)) {
            createWarningRecord(drug, 1,
                    String.format("药品【%s（%s）】库存%d持续低于安全库存%d，请尽快处理",
                            drug.getName(), drug.getDrugCode(), newStock, safetyStock));
        }
    }

    /**
     * 检查库存过高预警（超过最大库存）
     */
    private void checkOverstockWarning(Drug drug, Integer oldStock, Integer newStock) {
        Integer maxStock = drug.getMaxStock();

        // 如果最大库存未设置或为0，则不检查
        if (maxStock == null || maxStock <= 0) {
            return;
        }

        boolean oldOverMax = oldStock >= maxStock;
        boolean newOverMax = newStock >= maxStock;

        // 场景1：从正常库存变为超过最大库存（触发预警）
        if (!oldOverMax && newOverMax) {
            createWarningRecord(drug, 2,
                    String.format("药品【%s（%s）】库存%d超过最大库存%d，请控制进货",
                            drug.getName(), drug.getDrugCode(), newStock, maxStock));
            log.warn("【最大库存预警】药品{}库存超过最大库存，当前: {}，最大: {}",
                    drug.getName(), newStock, maxStock);
        }
        // 场景2：从超过最大库存恢复到正常库存（解除预警）
        else if (oldOverMax && !newOverMax) {
            markWarningsAsProcessed(drug.getId(), 2);
            log.info("【最大库存恢复】药品{}库存已恢复到最大库存以下，当前: {}",
                    drug.getName(), newStock);
        }
    }

    /**
     * 检查缺货预警（库存为0）
     */
    private void checkStockOutWarning(Drug drug, Integer oldStock, Integer newStock) {
        boolean oldZero = oldStock == 0;
        boolean newZero = newStock == 0;

        // 场景1：从有库存变为缺货（触发预警）
        if (!oldZero && newZero) {
            createWarningRecord(drug, 3,
                    String.format("药品【%s（%s）】已缺货，请立即补货",
                            drug.getName(), drug.getDrugCode()));
            log.warn("【缺货预警】药品{}已缺货", drug.getName());
        }
        // 场景2：从缺货恢复为有库存（解除预警）
        else if (oldZero && !newZero) {
            markWarningsAsProcessed(drug.getId(), 3);
            log.info("【缺货恢复】药品{}库存已恢复，当前库存: {}", drug.getName(), newStock);
        }
    }

    /**
     * 检查接近安全库存预警（在安全库存的1.2倍范围内）
     */
    private void checkStockApproachSafetyWarning(Drug drug, Integer oldStock, Integer newStock) {
        Integer safetyStock = drug.getSafetyStock();

        if (safetyStock == null || safetyStock <= 0) {
            return;
        }

        // 定义接近安全库存的范围（例如：安全库存的1.2倍）
        int warningThreshold = (int) (safetyStock * 1.2);

        boolean oldBelowWarning = oldStock <= warningThreshold;
        boolean newBelowWarning = newStock <= warningThreshold;

        // 场景：库存降到接近安全库存的水平（注意：这里不能触发低于安全库存的预警）
        if (!oldBelowWarning && newBelowWarning && newStock > safetyStock) {
            createWarningRecord(drug, 4,
                    String.format("药品【%s（%s）】库存%d接近安全库存%d，请注意库存变化",
                            drug.getName(), drug.getDrugCode(), newStock, safetyStock));
            log.info("【库存接近安全库存】药品{}库存接近安全库存，当前: {}，安全: {}",
                    drug.getName(), newStock, safetyStock);
        }
    }

    /**
     * 检查低于最小库存预警
     */
    private void checkStockBelowMinimumWarning(Drug drug, Integer oldStock, Integer newStock) {
        Integer minStock = drug.getMinStock();

        if (minStock == null || minStock <= 0) {
            return;
        }

        boolean oldBelowMin = oldStock <= minStock;
        boolean newBelowMin = newStock <= minStock;

        // 场景：库存低于最小库存（比安全库存更紧急）
        if (!oldBelowMin && newBelowMin) {
            createWarningRecord(drug, 5,
                    String.format("⚠️紧急：药品【%s（%s）】库存%d低于最小库存%d，请立即处理",
                            drug.getName(), drug.getDrugCode(), newStock, minStock));
            log.error("【最小库存预警】药品{}库存低于最小库存，当前: {}，最小: {}",
                    drug.getName(), newStock, minStock);
        }
        // 场景：从低于最小库存恢复到正常
        else if (oldBelowMin && !newBelowMin) {
            markWarningsAsProcessed(drug.getId(), 5);
            log.info("【最小库存恢复】药品{}库存已恢复到最小库存以上，当前: {}",
                    drug.getName(), newStock);
        }
    }

    /**
     * 检查已过期批次预警
     */
    private void checkExpiredBatchWarning(Drug drug, DrugBatch batch, long expiredDays) {
        // 检查是否已有未处理的同类预警
        LambdaQueryWrapper<DrugWarning> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(DrugWarning::getDrugId, drug.getId())
                .eq(DrugWarning::getWarningType, 6) // 6: 已过期预警
                .like(DrugWarning::getWarningMsg, batch.getBatchNumber()) // 关联具体批次
                .eq(DrugWarning::getIsProcessed, 0)
                .eq(DrugWarning::getIsDeleted, 0);

        long existingWarningCount = drugWarningMapper.selectCount(wrapper);

        // 如果没有未处理的同类预警，则创建新预警
        if (existingWarningCount == 0) {
            DrugWarning warning = new DrugWarning();
            warning.setDrugId(drug.getId());
            warning.setWarningType((byte)6); // 6: 已过期
            warning.setWarningMsg(String.format("【严重】药品【%s】批次【%s】已过期%d天，请立即处理！库存数量：%d",
                    drug.getName(), batch.getBatchNumber(), expiredDays, batch.getStockQuantity()));
            //warning.setWarningTime(LocalDateTime.now());
            warning.setIsProcessed((byte) 0);
            warning.setIsDeleted((byte) 0);

            drugWarningMapper.insert(warning);
            log.error("【已过期批次预警】药品: {}, 批次: {}, 已过期{}天, 库存: {}",
                    drug.getName(), batch.getBatchNumber(), expiredDays, batch.getStockQuantity());
        }
    }

    /**
     * 检查即将过期批次预警（30天内）
     */
    private void checkApproachingExpiryWarning(Drug drug, DrugBatch batch, long daysToExpiry) {
        // 检查是否已有未处理的同类预警
        LambdaQueryWrapper<DrugWarning> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(DrugWarning::getDrugId, drug.getId())
                .eq(DrugWarning::getWarningType, 7) // 7: 即将过期预警
                .like(DrugWarning::getWarningMsg, batch.getBatchNumber())
                .eq(DrugWarning::getIsProcessed, 0)
                .eq(DrugWarning::getIsDeleted, 0);

        long existingWarningCount = drugWarningMapper.selectCount(wrapper);

        // 如果没有未处理的同类预警，则创建新预警
        if (existingWarningCount == 0) {
            DrugWarning warning = new DrugWarning();
            warning.setDrugId(drug.getId());
            warning.setWarningType((byte)7); // 7: 即将过期
            warning.setWarningMsg(String.format("【注意】药品【%s】批次【%s】将在%d天后过期，请优先使用！库存数量：%d",
                    drug.getName(), batch.getBatchNumber(), daysToExpiry, batch.getStockQuantity()));
            //warning.setWarningTime(LocalDateTime.now());
            warning.setIsProcessed((byte) 0);
            warning.setIsDeleted((byte) 0);

            drugWarningMapper.insert(warning);
            log.warn("【即将过期批次预警】药品: {}, 批次: {}, {}天后过期, 库存: {}",
                    drug.getName(), batch.getBatchNumber(), daysToExpiry, batch.getStockQuantity());
        }
    }

    /**
     * 检查长期即将过期批次预警（90天内）
     */
    private void checkLongTermExpiryWarning(Drug drug, DrugBatch batch, long daysToExpiry) {
        // 长期预警每天只检查一次，避免重复
        if (!shouldTriggerDailyWarning(drug.getId(), 8, batch.getId())) {
            return;
        }

        // 检查是否已有未处理的同类预警
        LambdaQueryWrapper<DrugWarning> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(DrugWarning::getDrugId, drug.getId())
                .eq(DrugWarning::getWarningType, 8) // 8: 长期即将过期预警
                .like(DrugWarning::getWarningMsg, batch.getBatchNumber())
                .eq(DrugWarning::getIsProcessed, 0)
                .eq(DrugWarning::getIsDeleted, 0);

        long existingWarningCount = drugWarningMapper.selectCount(wrapper);

        if (existingWarningCount == 0) {
            DrugWarning warning = new DrugWarning();
            warning.setDrugId(drug.getId());
            warning.setWarningType((byte)8); // 8: 长期即将过期
            warning.setWarningMsg(String.format("【提醒】药品【%s】批次【%s】将在%d天后过期，请注意库存周转",
                    drug.getName(), batch.getBatchNumber(), daysToExpiry ));
            //warning.setWarningTime(LocalDateTime.now());
            warning.setIsProcessed((byte) 0);
            warning.setIsDeleted((byte) 0);

            drugWarningMapper.insert(warning);
            log.info("【长期过期预警】药品: {}, 批次: {}, {}天后过期",
                    drug.getName(), batch.getBatchNumber(), daysToExpiry);
        }
    }

    /**
     * 创建预警记录
     */
    private void createWarningRecord(Drug drug, Integer warningType, String warningMsg) {
        // 检查是否已有未处理的同类预警
        // 对于类型9（数据不一致预警），使用专门的检查方法
        if (warningType == 9 && hasExistingConsistencyWarning(drug.getId())) {
            log.debug("【跳过重复数据不一致预警】药品ID: {}, 预警类型: {} 已有未处理预警",
                    drug.getId(), warningType);
            return;
        }
        if (warningType != 9) {
            LambdaQueryWrapper<DrugWarning> wrapper = new LambdaQueryWrapper<>();
            wrapper.eq(DrugWarning::getDrugId, drug.getId())
                    .eq(DrugWarning::getWarningType, warningType)
                    .eq(DrugWarning::getIsProcessed, 0)
                    .eq(DrugWarning::getIsDeleted, 0);

            long existingWarningCount = drugWarningMapper.selectCount(wrapper);

            // 如果没有未处理的同类预警，则创建新预警
            if (existingWarningCount == 0) {
                DrugWarning warning = new DrugWarning();
                warning.setDrugId(drug.getId());
                warning.setWarningType(warningType.byteValue());
                warning.setWarningMsg(warningMsg);
                //warning.setWarningTime(LocalDateTime.now());
                warning.setIsProcessed((byte) 0);
                warning.setIsDeleted((byte) 0);

                drugWarningMapper.insert(warning);
                log.debug("【创建预警记录】药品ID: {}, 预警类型: {}, 消息: {}",
                        drug.getId(), warningType, warningMsg);
            } else {
                log.debug("【跳过重复预警】药品ID: {}, 预警类型: {} 已有未处理预警",
                        drug.getId(), warningType);
            }
        }}

    /**
     * 标记预警为已处理
     */
    private void markWarningsAsProcessed(Long drugId, Integer warningType) {
        LambdaUpdateWrapper<DrugWarning> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.eq(DrugWarning::getDrugId, drugId)
                .eq(DrugWarning::getWarningType, warningType)
                .eq(DrugWarning::getIsProcessed, 0)
                .eq(DrugWarning::getIsDeleted, 0)
                .set(DrugWarning::getIsProcessed, (byte) 1)
                .set(DrugWarning::getWarningTime, LocalDateTime.now());

        int updatedCount = drugWarningMapper.update(null, updateWrapper);
        if (updatedCount > 0) {
            log.debug("【标记预警为已处理】药品ID: {}, 预警类型: {}, 处理数量: {}",
                    drugId, warningType, updatedCount);
        }
    }

    /**
     * 标记过期预警为已处理
     */
    private void markExpiryWarningsAsProcessed(Long batchId) {
        // 这里假设我们可以通过batchId找到对应的预警
        // 由于DrugWarning表可能没有直接关联batchId，我们可以通过消息中的批次号来匹配
        // 这里简化处理：假设批次号是唯一的，通过消息内容匹配

        // 获取批次信息
        DrugBatch batch = drugBatchMapper.selectById(batchId);
        if (batch == null) {
            return;
        }

        // 查找包含该批次号的未处理预警
        LambdaUpdateWrapper<DrugWarning> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.in(DrugWarning::getWarningType, 6, 7, 8) // 所有过期相关预警
                .eq(DrugWarning::getIsProcessed, 0)
                .eq(DrugWarning::getIsDeleted, 0)
                .like(DrugWarning::getWarningMsg, batch.getBatchNumber()) // 通过批次号匹配
                .set(DrugWarning::getIsProcessed, (byte) 1)
                .set(DrugWarning::getWarningTime, LocalDateTime.now());

        int updatedCount = drugWarningMapper.update(null, updateWrapper);
        if (updatedCount > 0) {
            log.debug("【过期预警恢复】批次ID: {}, 批次号: {}, 已标记{}条过期预警为已处理",
                    batchId, batch.getBatchNumber(), updatedCount);
        }
    }

    /**
     * 检查是否需要触发每日预警（避免重复预警）
     */
    private boolean shouldTriggerDailyWarning(Long drugId, Integer warningType) {
        return shouldTriggerDailyWarning(drugId, warningType, null);
    }

    /**
     * 检查是否需要触发每日预警（带批次ID）
     */
    private boolean shouldTriggerDailyWarning(Long drugId, Integer warningType, Long batchId) {
        // 获取今天0点的时间
        LocalDateTime todayStart = LocalDate.now().atStartOfDay();

        LambdaQueryWrapper<DrugWarning> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(DrugWarning::getDrugId, drugId)
                .eq(DrugWarning::getWarningType, warningType)
                .ge(DrugWarning::getWarningTime, todayStart)  // 今天开始的预警
                .eq(DrugWarning::getIsDeleted, 0);

        // 如果是批次相关预警，尝试通过消息内容匹配批次
        if (batchId != null) {
            DrugBatch batch = drugBatchMapper.selectById(batchId);
            if (batch != null) {
                wrapper.like(DrugWarning::getWarningMsg, batch.getBatchNumber());
            }
        }

        long todayWarningCount = drugWarningMapper.selectCount(wrapper);

        // 如果今天还没有触发过此类预警，则允许触发
        return todayWarningCount == 0;
    }

    //public long getUnprocessedWarningCount(Long drugId) {
    //  LambdaQueryWrapper<DrugWarning> wrapper = new LambdaQueryWrapper<>();
    //wrapper.eq(DrugWarning::getDrugId, drugId)
    //      .eq(DrugWarning::getIsProcessed, 0)
    //    .eq(DrugWarning::getIsDeleted, 0);
//
    //      return drugWarningMapper.selectCount(wrapper);
    //}

    //public List<DrugWarning> getDrugWarnings(Long drugId, Boolean isProcessed) {
    //LambdaQueryWrapper<DrugWarning> wrapper = new LambdaQueryWrapper<>();
    //wrapper.eq(DrugWarning::getDrugId, drugId)
    //    .eq(DrugWarning::getIsDeleted, 0)
    //      .orderByDesc(DrugWarning::getWarningTime);

    //if (isProcessed != null) {
    //  wrapper.eq(DrugWarning::getIsProcessed, isProcessed ? 1 : 0);
    //}

    //  return drugWarningMapper.selectList(wrapper);
    //}
    @Override
    public IPage<DrugWarningDTO> pageQuery(DrugWarningQuery query) {
        log.info("【分页查询预警】查询参数: {}", query);

        // 1. 创建分页对象
        Page<DrugWarning> page = new Page<>(query.getPageNum(), query.getPageSize());

        // 2. 构建查询条件
        LambdaQueryWrapper<DrugWarning> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(DrugWarning::getIsDeleted, 0); // 未删除

        // 条件筛选
        if (query.getDrugId() != null) {
            wrapper.eq(DrugWarning::getDrugId, query.getDrugId());
        }
        if (query.getWarningType() != null) {
            wrapper.eq(DrugWarning::getWarningType, query.getWarningType());
        }
        if (query.getIsProcessed() != null) {
            wrapper.eq(DrugWarning::getIsProcessed, query.getIsProcessed());
        }
        if (query.getStartTime() != null) {
            wrapper.ge(DrugWarning::getWarningTime, query.getStartTime());
        }
        if (query.getEndTime() != null) {
            wrapper.le(DrugWarning::getWarningTime, query.getEndTime());
        }
        if (query.getWarehouseId() != null) {
            wrapper.eq(DrugWarning::getWarehouseId, query.getWarehouseId());
        }
        // 药品名称/编码模糊查询（需要关联drug表）
        if (StringUtils.isNotBlank(query.getDrugName()) || StringUtils.isNotBlank(query.getDrugCode())) {
            // 先查询符合条件的药品ID
            LambdaQueryWrapper<Drug> drugWrapper = new LambdaQueryWrapper<>();
            drugWrapper.eq(Drug::getIsDeleted, 0);
            if (StringUtils.isNotBlank(query.getDrugName())) {
                drugWrapper.like(Drug::getName, query.getDrugName());
            }
            if (StringUtils.isNotBlank(query.getDrugCode())) {
                drugWrapper.like(Drug::getDrugCode, query.getDrugCode());
            }
            List<Drug> drugs = drugMapper.selectList(drugWrapper);
            if (!CollectionUtils.isEmpty(drugs)) {
                List<Long> drugIds = drugs.stream().map(Drug::getId).collect(Collectors.toList());
                wrapper.in(DrugWarning::getDrugId, drugIds);
            } else {
                // 如果没有符合条件的药品，返回空结果
                return new Page<>(query.getPageNum(), query.getPageSize());
            }
        }

        // 排序
        if ("warning_time".equals(query.getOrderBy())) {
            if ("asc".equalsIgnoreCase(query.getOrderType())) {
                wrapper.orderByAsc(DrugWarning::getWarningTime);
            } else {
                wrapper.orderByDesc(DrugWarning::getWarningTime);
            }
        }

        // 3. 执行分页查询
        IPage<DrugWarning> warningPage = page(page, wrapper);

        // 4. 转换为DTO
        return warningPage.convert(this::convertToDTO);
    }

    @Override
    public boolean processWarning(Long warningId) {
        try {
            // 使用TransactionTemplate确保事务
            return transactionTemplate.execute(status -> {
                int maxRetries = 3;
                for (int attempt = 0; attempt < maxRetries; attempt++) {
                    DrugWarning warning = drugWarningMapper.selectById(warningId);
                    if (warning == null) {
                        throw new RuntimeException("预警不存在");
                    }
                    // 获取当前处理人信息
                    Long currentUserId = SecurityUtil.getCurrentUserId();
                    String currentUsername = SecurityUtil.getCurrentUsername();
                    warning.setIsProcessed((byte) 1);
                    warning.setProcessedBy(currentUserId);
                    if (currentUsername != null) {
                        warning.setProcessRemark("处理人：" + currentUsername + "，处理时间：" +
                                LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
                    }
                    if (drugWarningMapper.updateById(warning) > 0) {
                        log.info("预警已处理，预警ID: {}, 药品ID: {}, 处理人ID: {}, 处理人: {}",
                                warningId, warning.getDrugId(), currentUserId, currentUsername);
                        return true;
                    }
                    // 乐观锁冲突检查
                    DrugWarning fresh = drugWarningMapper.selectById(warningId);
                    if (fresh != null && !fresh.getVersion().equals(warning.getVersion())) {
                        if (attempt == maxRetries - 1) {
                            throw new RuntimeException("预警已被他人处理，请刷新后重试");
                        }
                        continue;
                    }
                    throw new RuntimeException("处理预警失败");
                }
                return false;
            });
        } catch (RuntimeException e) {
            log.error("处理预警失败", e);
            throw e; // 抛出以便上层感知
        } catch (Exception e) {
            log.error("处理预警失败", e);
            throw new BusinessException(500, "处理预警失败: " + e.getMessage());
        }
    }


    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> getWarningStatistics(Long drugId, Integer warningType, Boolean onlyUnprocessed) {
        Map<String, Object> statistics = new HashMap<>();

        // 1. 预警总数
        LambdaQueryWrapper<DrugWarning> countWrapper = new LambdaQueryWrapper<>();
        countWrapper.eq(DrugWarning::getIsDeleted, 0);
        if (drugId != null) countWrapper.eq(DrugWarning::getDrugId, drugId);
        if (warningType != null) countWrapper.eq(DrugWarning::getWarningType, warningType);
        if (Boolean.TRUE.equals(onlyUnprocessed)) countWrapper.eq(DrugWarning::getIsProcessed, 0);

        Long totalCount = drugWarningMapper.selectCount(countWrapper);
        statistics.put("totalCount", totalCount);

        // 2. 按预警类型分组统计（使用XML中的SQL）
        List<Map<String, Object>> typeStats = drugWarningMapper.selectWarningTypeStatistics(drugId, onlyUnprocessed);
        statistics.put("typeStatistics", typeStats);

        // 3. 按处理状态统计（使用XML中的SQL）
        List<Map<String, Object>> statusStats = drugWarningMapper.selectProcessStatusStatistics(drugId, warningType);
        statistics.put("statusStatistics", statusStats);

        // 4. 近7天预警趋势（使用XML中的SQL）
        List<Map<String, Object>> trendStats = drugWarningMapper.selectRecentTrendStatistics(7, drugId);
        statistics.put("trendStatistics", trendStats);

        return statistics;
    }

    @Override
    public void checkAllBatchesExpiryWarning() {
        log.info("【开始全量批次过期预警检查】");

        // 获取所有未删除的药品ID
        LambdaQueryWrapper<Drug> drugWrapper = new LambdaQueryWrapper<>();
        drugWrapper.eq(Drug::getIsDeleted, 0)
                .select(Drug::getId);
        List<Drug> drugs = drugMapper.selectList(drugWrapper);

        if (CollectionUtils.isEmpty(drugs)) {
            log.info("【全量批次过期预警检查】没有找到有效药品");
            return;
        }

        int total = drugs.size();
        int processed = 0;

        for (Drug drug : drugs) {
            try {
                // 用transactionTemplate包裹，确保每次检查都有独立事务
                transactionTemplate.execute(status -> {
                    checkBatchExpiryWarningInternal(drug.getId());
                    return null;
                });
                processed++;
            } catch (Exception e) {
                log.error("【全量批次过期预警检查异常】药品ID: {}, 错误: {}", drug.getId(), e.getMessage());
            }
        }

        log.info("【全量批次过期预警检查完成】共检查{}个药品，成功处理{}个", total, processed);
    }

    @Override
    public IPage<DrugWarningDTO> getDrugWarnings(Long drugId, Boolean onlyUnprocessed, Integer pageNum, Integer pageSize) {
        log.info("【查询药品预警】药品ID: {}, 仅未处理: {}", drugId, onlyUnprocessed);

        // 设置分页参数
        pageNum = Optional.ofNullable(pageNum).orElse(1);
        pageSize = Optional.ofNullable(pageSize).orElse(10);

        Page<DrugWarning> page = new Page<>(pageNum, pageSize);
        LambdaQueryWrapper<DrugWarning> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(DrugWarning::getDrugId, drugId)
                .eq(DrugWarning::getIsDeleted, 0)
                .orderByDesc(DrugWarning::getWarningTime);

        if (Boolean.TRUE.equals(onlyUnprocessed)) {
            wrapper.eq(DrugWarning::getIsProcessed, 0);
        }

        IPage<DrugWarning> warningPage = page(page, wrapper);
        return warningPage.convert(this::convertToDTO);
    }

    /**
     * 将DrugWarning转换为DrugWarningDTO
     */
    private DrugWarningDTO convertToDTO(DrugWarning warning) {
        if (warning == null) {
            return null;
        }

        DrugWarningDTO dto = new DrugWarningDTO();
        BeanUtils.copyProperties(warning, dto);

        // 获取药品信息
        Drug drug = drugMapper.selectById(warning.getDrugId());
        if (drug != null) {
            dto.setDrugName(drug.getName());
            dto.setDrugCode(drug.getDrugCode());
            dto.setSpecification(drug.getSpecification());
        }

        // 设置预警类型描述
        dto.setWarningTypeDesc(getWarningTypeDesc(warning.getWarningType()));
        // 获取处理人详细信息
        if (warning.getProcessedBy() != null) {
            dto.setProcessedBy(warning.getProcessedBy());
            // 查询处理人信息
            try {
                SysUser processedUser = sysUserService.getById(warning.getProcessedBy());
                if (processedUser != null) {
                    dto.setProcessedUsername(processedUser.getUsername());
                    dto.setProcessedRealName(processedUser.getRealName());
                }
            } catch (Exception e) {
                log.warn("获取处理人信息失败，用户ID: {}", warning.getProcessedBy(), e);
            }
        }
        dto.setProcessedTime(warning.getProcessedTime());
        dto.setProcessRemark(warning.getProcessRemark());

        return dto;
    }

    /**
     * 获取预警类型描述
     */
    private String getWarningTypeDesc(Byte warningType) {
        if (warningType == null) return "未知";

        return switch (warningType) {
            case 1 -> "低于安全库存";
            case 2 -> "高于最大库存";
            case 3 -> "缺货";
            case 4 -> "接近安全库存";
            case 5 -> "低于最小库存";
            case 6 -> "批次已过期";
            case 7 -> "批次即将过期(30天内)";
            case 8 -> "批次长期即将过期(90天内)";
            case 9 -> "数据不一致";
            case 10 -> "仓库超容";
            case 11 -> "仓库超容";
            case 12 -> "仓库接近满容";
            case 13 -> "仓库即将满容";
            default -> "未知类型(" + warningType + ")";
        };
    }
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void checkAndCreateConsistencyWarning(Long drugId) {
        log.info("【开始检查药品批次与主表数据一致性】药品ID: {}", drugId);

        int totalChecked = 0;
        int warningsCreated = 0;

        try {
            // 1. 获取药品列表
            LambdaQueryWrapper<Drug> drugWrapper = new LambdaQueryWrapper<>();
            drugWrapper.eq(Drug::getIsDeleted, 0)
                       .eq(Drug::getStatus, 1);
            if (drugId != null) {
                drugWrapper.eq(Drug::getId, drugId);
            }
            List<Drug> drugs = drugMapper.selectList(drugWrapper);

            if (CollectionUtils.isEmpty(drugs)) {
                log.warn("【一致性检查】未找到有效药品");
                return;
            }

            // 2. 为每个药品检查并生成预警
            for (Drug drug : drugs) {
                try {
                    boolean created = checkSingleDrugAndCreateWarning(drug);
                    totalChecked++;
                    if (created) {
                        warningsCreated++;
                    }
                } catch (Exception e) {
                    log.error("【一致性检查异常】药品ID: {}, 名称: {}, 错误: {}",
                            drug.getId(), drug.getName(), e.getMessage());
                }
            }

            log.info("【药品批次与主表数据一致性检查完成】共检查{}个药品，生成{}个预警",
                    totalChecked, warningsCreated);

        } catch (Exception e) {
            log.error("【一致性检查】整体异常", e);
            throw new RuntimeException("检查失败: " + e.getMessage());
        }
    }

    /**
     * 检查单个药品并生成不一致预警
     */
    private boolean checkSingleDrugAndCreateWarning(Drug drug) {
        boolean warningCreated = false;
        if (drug.getStatus() == 0) {
            log.debug("【一致性检查】药品ID={} 已停用，跳过", drug.getId());
            return false;
        }
        // 检查是否已有未处理的一致性预警
        if (hasExistingConsistencyWarning(drug.getId())) {
            log.debug("【一致性检查】药品ID={} 已有未处理的一致性预警，跳过", drug.getId());
            return false;
        }

        // 获取药品的所有有效批次
        LambdaQueryWrapper<DrugBatch> batchWrapper = new LambdaQueryWrapper<>();
        batchWrapper.eq(DrugBatch::getDrugId, drug.getId())
                .eq(DrugBatch::getIsDeleted, 0)
                .eq(DrugBatch::getStatus, 1);

        List<DrugBatch> batches = drugBatchMapper.selectList(batchWrapper);
        int batchCount = CollectionUtils.isEmpty(batches) ? 0 : batches.size();

        // 构建不一致信息
        StringBuilder inconsistentInfo = new StringBuilder();
        List<String> inconsistentFields = new ArrayList<>();

        // 1. 检查库存一致性
        int batchTotalStock = batches.stream()
                .mapToInt(DrugBatch::getStockQuantity)
                .sum();

        if (drug.getStockQuantity() != batchTotalStock) {
            inconsistentFields.add("库存");
            inconsistentInfo.append(String.format("药品库存(%d)与批次库存总和(%d)不一致",
                    drug.getStockQuantity(), batchTotalStock));
        }

        // 2. 检查仓库一致性（如果有批次的话）
        if (!CollectionUtils.isEmpty(batches)) {
            // 找出批次的主要仓库（库存最多的仓库）
            Map<Long, Integer> warehouseStockMap = new HashMap<>();
            for (DrugBatch batch : batches) {
                if (batch.getWarehouseId() != null) {
                    warehouseStockMap.merge(batch.getWarehouseId(),
                            batch.getStockQuantity(), Integer::sum);
                }
            }

            if (!warehouseStockMap.isEmpty()) {
                Map.Entry<Long, Integer> mainWarehouse = warehouseStockMap.entrySet()
                        .stream()
                        .max(Map.Entry.comparingByValue())
                        .orElse(null);

                if (mainWarehouse != null && !Objects.equals(drug.getWarehouseId(), mainWarehouse.getKey())) {
                    inconsistentFields.add("仓库");
                    if (inconsistentInfo.length() > 0) {
                        inconsistentInfo.append("; ");
                    }
                    inconsistentInfo.append(String.format("药品仓库ID(%d)与批次主要仓库ID(%d)不一致",
                            drug.getWarehouseId(), mainWarehouse.getKey()));
                }
            }
        }

        // 3. 如果有不一致，生成预警
        if (!inconsistentFields.isEmpty()) {
            DrugWarning warning = new DrugWarning();
            warning.setDrugId(drug.getId());
            warning.setWarningType((byte) 9); // 使用新的预警类型9表示数据不一致
            warning.setWarningMsg(String.format("【数据不一致】药品【%s(%s)】%s。%s",
                    drug.getName(), drug.getDrugCode(),
                    String.join("、", inconsistentFields) + "不一致",
                    inconsistentInfo.toString()));
            //warning.setWarningTime(LocalDateTime.now());
            warning.setIsProcessed((byte) 0);
            warning.setIsDeleted((byte) 0);

            drugWarningMapper.insert(warning);
            warningCreated = true;

            log.warn("【生成数据不一致预警】药品ID={}, 药品名称={}, 不一致字段: {}",
                    drug.getId(), drug.getName(), inconsistentFields);
        }

        return warningCreated;
    }

    /**
     * 检查是否已有未处理的一致性预警
     */
    private boolean hasExistingConsistencyWarning(Long drugId) {
        LambdaQueryWrapper<DrugWarning> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(DrugWarning::getDrugId, drugId)
                .eq(DrugWarning::getWarningType, 9) // 一致性预警类型
                .eq(DrugWarning::getIsProcessed, 0)
                .eq(DrugWarning::getIsDeleted, 0);

        return drugWarningMapper.selectCount(wrapper) > 0;
    }
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void refreshAllWarningsAndCreate() {
        log.info("【开始全量预警刷新】");

        long startTime = System.currentTimeMillis();
        int totalDrugs = 0;
        int warningsCreated = 0;

        try {
            // 1. 获取所有有效药品
            LambdaQueryWrapper<Drug> drugWrapper = new LambdaQueryWrapper<>();
            drugWrapper.eq(Drug::getIsDeleted, 0)
                    .eq(Drug::getStatus, 1);
            List<Drug> drugs = drugMapper.selectList(drugWrapper);

            if (CollectionUtils.isEmpty(drugs)) {
                log.info("【全量预警刷新】未找到有效药品");
                return;
            }

            totalDrugs = drugs.size();

            // 2. 为每个药品执行所有预警检查
            for (Drug drug : drugs) {
                try {
                    int beforeCount = getUnprocessedWarningCount(drug.getId());

                    // 2.1 执行库存预警检查（已存在的checkInventoryWarning方法会处理重复预警）
                    Integer currentStock = drug.getStockQuantity();
                    checkInventoryWarning(drug, currentStock, currentStock);

                    // 2.2 执行批次过期预警检查
                    checkBatchExpiryWarningInternal(drug.getId());

                    // 2.3 执行数据一致性检查
                    checkSingleDrugAndCreateWarning(drug);

                    int afterCount = getUnprocessedWarningCount(drug.getId());
                    int added = afterCount - beforeCount;

                    if (added > 0) {
                        warningsCreated += added;
                    }

                } catch (Exception e) {
                    log.error("【预警刷新异常】药品ID: {}, 药品名称: {}, 错误: {}",
                            drug.getId(), drug.getName(), e.getMessage());
                }
            }
            checkWarehouseCapacityWarning();
            recheckWarnings(-1L);
            long costTime = System.currentTimeMillis() - startTime;
            log.info("【全量预警刷新完成】检查{}个药品，生成{}个新预警，耗时{}ms",
                    totalDrugs, warningsCreated, costTime);

        } catch (Exception e) {
            log.error("【全量预警刷新】整体异常", e);
            throw new RuntimeException("全量预警刷新失败: " + e.getMessage());
        }
    }

    /**
     * 获取药品的未处理预警数量
     */
    private int getUnprocessedWarningCount(Long drugId) {
        LambdaQueryWrapper<DrugWarning> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(DrugWarning::getDrugId, drugId)
                .eq(DrugWarning::getIsProcessed, 0)
                .eq(DrugWarning::getIsDeleted, 0);

        return drugWarningMapper.selectCount(wrapper).intValue();
    }
    /**
     * 检查仓库容量预警
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void checkWarehouseCapacityWarning() {
        log.info("【开始检查仓库容量预警】");

        try {
            // 获取所有未删除的仓库
            LambdaQueryWrapper<Warehouse> wrapper = new LambdaQueryWrapper<>();
            wrapper.eq(Warehouse::getIsDeleted, 0)
                    .eq(Warehouse::getStatus, 1); // 状态正常的仓库

            List<Warehouse> warehouses = warehouseMapper.selectList(wrapper);

            if (warehouses == null || warehouses.isEmpty()) {
                log.info("【仓库容量预警】没有找到有效仓库");
                return;
            }

            int warningCount = 0;

            for (Warehouse warehouse : warehouses) {
                try {
                    checkSingleWarehouseCapacity(warehouse);
                    warningCount++;
                } catch (Exception e) {
                    log.error("【仓库容量预警异常】仓库ID: {}, 名称: {}, 错误: {}",
                            warehouse.getId(), warehouse.getWarehouseName(), e.getMessage());
                }
            }

            log.info("【仓库容量预警完成】检查了 {} 个仓库，发现 {} 个预警",
                    warehouses.size(), warningCount);

        } catch (Exception e) {
            log.error("【仓库容量预警失败】错误: {}", e.getMessage(), e);
            throw new BusinessException(500, "仓库容量预警检查失败: " + e.getMessage());
        }
    }

    /**
     * 检查单个仓库容量
     */
    private void checkSingleWarehouseCapacity(Warehouse warehouse) {
        if (warehouse == null) {
            return;
        }

        Integer currentQuantity = warehouse.getCurrentQuantity();
        Integer capacity = warehouse.getCapacity();

        if (currentQuantity == null || capacity == null) {
            return;
        }

        // 计算使用率和可用容量
        double usageRate = (double) currentQuantity / capacity * 100;
        int availableCapacity = capacity - currentQuantity;

        // 1. 检查是否超容（超过100%）
        if (currentQuantity > capacity) {
            createWarehouseCapacityWarning(warehouse, 10, "超容",
                    String.format("仓库【%s(%s)】已超容！当前库存: %d，容量: %d，超容: %d，使用率: %.1f%%",
                            warehouse.getWarehouseName(), warehouse.getWarehouseCode(),
                            currentQuantity, capacity, currentQuantity - capacity, usageRate));
        }
        // 2. 检查是否即将满容（使用率超过90%）
        else if (usageRate > 90) {
            createWarehouseCapacityWarning(warehouse, 11, "即将满容",
                    String.format("仓库【%s(%s)】即将满容！当前库存: %d，容量: %d，可用容量: %d，使用率: %.1f%%",
                            warehouse.getWarehouseName(), warehouse.getWarehouseCode(),
                            currentQuantity, capacity, availableCapacity, usageRate));
        }
        // 3. 检查是否接近满容（使用率超过80%）
        else if (usageRate > 80) {
            createWarehouseCapacityWarning(warehouse, 12, "接近满容",
                    String.format("仓库【%s(%s)】接近满容！当前库存: %d，容量: %d，可用容量: %d，使用率: %.1f%%",
                            warehouse.getWarehouseName(), warehouse.getWarehouseCode(),
                            currentQuantity, capacity, availableCapacity, usageRate));
        }
        // 4. 如果恢复正常（使用率低于70%），标记相关预警为已处理
        else if (usageRate < 70) {
            markWarehouseCapacityWarningsAsProcessed(warehouse.getId());
        }
    }

    /**
     * 创建仓库容量预警
     */
    private void createWarehouseCapacityWarning(Warehouse warehouse, int warningType,
                                                String typeDesc, String warningMsg) {
        // 检查是否已有未处理的同类预警
        LambdaQueryWrapper<DrugWarning> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(DrugWarning::getDrugId, null) // 仓库预警没有药品ID
                .eq(DrugWarning::getWarningType, warningType)
                .like(DrugWarning::getWarningMsg, warehouse.getWarehouseCode())
                .eq(DrugWarning::getIsProcessed, 0)
                .eq(DrugWarning::getIsDeleted, 0);

        long existingCount = drugWarningMapper.selectCount(wrapper);

        // 如果没有未处理的同类预警，则创建新预警
        if (existingCount == 0) {
            DrugWarning warning = new DrugWarning();
            warning.setDrugId(-1L); // 或者 0L，表示这是一个仓库预警，不是药品预警
            warning.setWarningType((byte) warningType);
            warning.setWarningMsg(warningMsg);
            //warning.setWarningTime(LocalDateTime.now());
            warning.setIsProcessed((byte) 0);
            warning.setIsDeleted((byte) 0);

            // 可以添加一个扩展字段来存储仓库ID，或者使用备注字段
            String remark = String.format("仓库ID:%d,仓库名称:%s,容量预警类型:%s",
                    warehouse.getId(), warehouse.getWarehouseName(), typeDesc);
            warning.setProcessRemark(remark);

            drugWarningMapper.insert(warning);

            log.warn("【仓库容量预警】{} - 仓库: {}，当前库存: {}，容量: {}",
                    typeDesc, warehouse.getWarehouseName(),
                    warehouse.getCurrentQuantity(), warehouse.getCapacity());
        }
    }

    /**
     * 标记仓库容量预警为已处理
     */
    private void markWarehouseCapacityWarningsAsProcessed(Long warehouseId) {
        if (warehouseId == null) {
            return;
        }

        // 通过备注字段中的仓库ID来匹配预警
        LambdaUpdateWrapper<DrugWarning> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.in(DrugWarning::getWarningType, 10, 11, 12) // 所有容量预警类型
                .eq(DrugWarning::getIsProcessed, 0)
                .eq(DrugWarning::getIsDeleted, 0)
                .like(DrugWarning::getProcessRemark, "仓库ID:" + warehouseId + ",")
                .set(DrugWarning::getIsProcessed, (byte) 1)
                .set(DrugWarning::getWarningTime, LocalDateTime.now());

        int updatedCount = drugWarningMapper.update(null, updateWrapper);

        if (updatedCount > 0) {
            log.info("【仓库容量预警恢复】仓库ID: {}，已标记 {} 条容量预警为已处理",
                    warehouseId, updatedCount);
        }
    }

    /**
     * 刷新仓库容量预警
     * 这个方法应该在刷新仓库库存后调用
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void refreshWarehouseCapacityWarnings() {
        checkWarehouseCapacityWarning();
    }
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recheckWarnings(Long drugId) {
        log.info("【重新检查预警状态】开始，药品ID: {}", drugId);

        try {
            // 1. 获取需要重新检查的未处理预警（最近3天内）
            LambdaQueryWrapper<DrugWarning> wrapper = new LambdaQueryWrapper<>();
            wrapper.eq(DrugWarning::getIsProcessed, 0)
                    .eq(DrugWarning::getIsDeleted, 0)
                    .ge(DrugWarning::getWarningTime, LocalDateTime.now().minusDays(60))
                    .orderByAsc(DrugWarning::getId);

            if (drugId != null) {
                wrapper.eq(DrugWarning::getDrugId, drugId);
            } else {
                wrapper.last("LIMIT 50"); // 限制每次检查数量
            }

            List<DrugWarning> warnings = drugWarningMapper.selectList(wrapper);

            if (warnings.isEmpty()) {
                log.info("【重新检查预警】没有需要重新检查的预警");
                return;
            }

            // 2. 重新检查每个预警
            int updated = 0;
            int processed = 0;

            for (DrugWarning warning : warnings) {
                try {
                    boolean changed = recheckSingleWarning(warning);

                    if (changed) {
                        // 条件不再满足，标记为已处理
                        // ========== 乐观锁重试 ==========
                        boolean success = false;
                        int maxRetries = 3;
                        for (int attempt = 0; attempt < maxRetries; attempt++) {
                            DrugWarning latestWarning = drugWarningMapper.selectById(warning.getId());
                            if (latestWarning == null) break;
                            latestWarning.setIsProcessed((byte) 1);
                            latestWarning.setProcessRemark("数据已变化，自动处理");
                            latestWarning.setWarningTime(LocalDateTime.now());
                            if (drugWarningMapper.updateById(latestWarning) > 0) {
                                success = true;
                                processed++;
                                break;
                            }
                            if (attempt == maxRetries - 1) {
                                log.error("【重新检查预警】标记预警失败，ID: {} 乐观锁冲突", warning.getId());
                            }
                        }
                        // =================================
                    } else {
                        // 条件仍然满足，检查是否需要更新
                        Drug drug = drugMapper.selectById(warning.getDrugId());
                        if (drug != null && shouldUpdateWarning(warning, drug)) {
                            // ========== 乐观锁重试 ==========
                            int maxRetries = 3;
                            for (int attempt = 0; attempt < maxRetries; attempt++) {
                                DrugWarning latestWarning = drugWarningMapper.selectById(warning.getId());
                                if (latestWarning == null) break;
                                updateWarningMessage(latestWarning, drug);
                                if (drugWarningMapper.updateById(latestWarning) > 0) {
                                    updated++;
                                    break;
                                }
                                if (attempt == maxRetries - 1) {
                                    log.error("【重新检查预警】更新消息失败，ID: {} 乐观锁冲突", warning.getId());
                                }
                            }
                            // =================================
                        }
                    }
                } catch (Exception e) {
                    log.error("【重新检查预警失败】预警ID: {}, 错误: {}", warning.getId(), e.getMessage());
                }
            }

            log.info("【重新检查预警完成】检查了 {} 个预警，处理了 {} 个，更新了 {} 个",
                    warnings.size(), processed, updated);

        } catch (Exception e) {
            log.error("【重新检查预警异常】药品ID: {}, 错误: {}", drugId, e.getMessage(), e);
            throw new BusinessException(500, "重新检查预警失败: " + e.getMessage());
        }
    }

    /**
     * 重新检查单个预警条件是否还满足
     */
    private boolean recheckSingleWarning(DrugWarning warning) {
        if (warning == null || warning.getDrugId() == null) {
            return false;
        }
        // 特殊处理仓库容量预警（drugId = -1）
        if (warning.getDrugId() != null && warning.getDrugId() == -1) {
            return recheckWarehouseCapacityWarning(warning);
        }

        if (warning.getDrugId() == null) {
            return false;
        }
        Drug drug = drugMapper.selectById(warning.getDrugId());
        if (drug == null || drug.getIsDeleted() == 1|| drug.getStatus() == 0) {
            return true; // 药品已删除，标记为已处理
        }

        // 根据预警类型检查条件是否还满足
        return switch (warning.getWarningType()) {
            case 1 -> drug.getStockQuantity() > (drug.getSafetyStock() != null ? drug.getSafetyStock() : 0);
            case 2 -> drug.getStockQuantity() < (drug.getMaxStock() != null ? drug.getMaxStock() : Integer.MAX_VALUE);
            case 3 -> drug.getStockQuantity() > 0;
            case 4 -> drug.getStockQuantity() > (int)((drug.getSafetyStock() != null ? drug.getSafetyStock() : 0) * 1.2);
            case 5 -> drug.getStockQuantity() > (drug.getMinStock() != null ? drug.getMinStock() : 0);
            case 6, 7, 8 -> recheckBatchExpiryWarning(warning, drug);
            default -> false;
        };
    }

    /**
     * 重新检查批次过期预警
     */
    private boolean recheckBatchExpiryWarning(DrugWarning warning, Drug drug) {
        // 从预警消息中提取批次号
        String batchNumber = extractBatchNumber(warning.getWarningMsg());
        if (batchNumber == null) {
            return false;
        }

        // 查询批次
        LambdaQueryWrapper<DrugBatch> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(DrugBatch::getBatchNumber, batchNumber)
                .eq(DrugBatch::getDrugId, drug.getId())
                .eq(DrugBatch::getIsDeleted, 0);

        DrugBatch batch = drugBatchMapper.selectOne(wrapper);
        if (batch == null || batch.getExpiryDate() == null) {
            return true; // 批次已删除或无效
        }

        // 检查过期状态
        long daysToExpiry = ChronoUnit.DAYS.between(LocalDate.now(), batch.getExpiryDate());

        return switch (warning.getWarningType()) {
            case 6 -> daysToExpiry >= 0; // 已过期 -> 如果现在不过期了
            case 7 -> daysToExpiry > 30; // 即将过期 -> 如果现在不是30天内了
            case 8 -> daysToExpiry > 90; // 长期即将过期 -> 如果现在不是90天内了
            default -> false;
        };
    }

    /**
     * 提取批次号
     */
    private String extractBatchNumber(String warningMsg) {
        if (warningMsg == null) return null;

        // 查找【】中的批次号
        int start = warningMsg.indexOf("【");
        int end = warningMsg.indexOf("】");
        if (start >= 0 && end > start) {
            return warningMsg.substring(start + 1, end);
        }
        return null;
    }

    /**
     * 检查是否需要更新预警消息
     */
    private boolean shouldUpdateWarning(DrugWarning warning, Drug drug) {
        // 过期预警需要更新剩余天数
        if (warning.getWarningType() >= 6 && warning.getWarningType() <= 8) {
            String batchNumber = extractBatchNumber(warning.getWarningMsg());
            if (batchNumber != null) {
                LambdaQueryWrapper<DrugBatch> wrapper = new LambdaQueryWrapper<>();
                wrapper.eq(DrugBatch::getBatchNumber, batchNumber)
                        .eq(DrugBatch::getDrugId, drug.getId())
                        .eq(DrugBatch::getIsDeleted, 0);

                DrugBatch batch = drugBatchMapper.selectOne(wrapper);
                if (batch != null && batch.getExpiryDate() != null) {
                    long daysToExpiry = ChronoUnit.DAYS.between(LocalDate.now(), batch.getExpiryDate());
                    String expectedMsg = buildExpiryWarningMessage(warning.getWarningType(), drug, batch, daysToExpiry);
                    return !expectedMsg.equals(warning.getWarningMsg());
                }
            }
        }
        return false;
    }

    /**
     * 更新预警消息
     */
    private void updateWarningMessage(DrugWarning warning, Drug drug) {
        if (warning.getWarningType() >= 6 && warning.getWarningType() <= 8) {
            String batchNumber = extractBatchNumber(warning.getWarningMsg());
            if (batchNumber != null) {
                LambdaQueryWrapper<DrugBatch> wrapper = new LambdaQueryWrapper<>();
                wrapper.eq(DrugBatch::getBatchNumber, batchNumber)
                        .eq(DrugBatch::getDrugId, drug.getId())
                        .eq(DrugBatch::getIsDeleted, 0);

                DrugBatch batch = drugBatchMapper.selectOne(wrapper);
                if (batch != null && batch.getExpiryDate() != null) {
                    long daysToExpiry = ChronoUnit.DAYS.between(LocalDate.now(), batch.getExpiryDate());
                    warning.setWarningMsg(buildExpiryWarningMessage(warning.getWarningType(), drug, batch, daysToExpiry));
                }
            }
        }
        warning.setWarningTime(LocalDateTime.now());
    }

    /**
     * 构建过期预警消息
     */
    private String buildExpiryWarningMessage(int warningType, Drug drug, DrugBatch batch, long daysToExpiry) {
        String typeDesc = getWarningTypeDesc((byte)warningType);
        if (daysToExpiry < 0) {
            return String.format("【%s】药品【%s】批次【%s】已过期%d天，库存%d",
                    typeDesc, drug.getName(), batch.getBatchNumber(),
                    Math.abs(daysToExpiry), batch.getStockQuantity());
        } else {
            return String.format("【%s】药品【%s】批次【%s】将在%d天后过期，库存%d",
                    typeDesc, drug.getName(), batch.getBatchNumber(),
                    daysToExpiry, batch.getStockQuantity());
        }
    }
    /**
     * 重新检查仓库容量预警
     * 返回true表示预警条件不再满足（可以标记为已处理）
     * 返回false表示预警条件仍然满足（保持未处理）
     */
    private boolean recheckWarehouseCapacityWarning(DrugWarning warning) {
        try {
            // 从备注中提取仓库ID
            Long warehouseId = extractWarehouseIdFromRemark(warning.getProcessRemark());
            if (warehouseId == null) {
                log.warn("【重新检查仓库预警】无法从备注中提取仓库ID，预警ID: {}", warning.getId());
                return true; // 无法检查，标记为已处理
            }

            // 查询仓库信息
            Warehouse warehouse = warehouseMapper.selectById(warehouseId);
            if (warehouse == null || warehouse.getIsDeleted() == 1) {
                return true; // 仓库已删除，标记为已处理
            }

            // 获取当前仓库容量数据
            Integer currentQuantity = warehouse.getCurrentQuantity();
            Integer capacity = warehouse.getCapacity();

            if (currentQuantity == null || capacity == null) {
                return false; // 数据不全，保持原状
            }

            double usageRate = (double) currentQuantity / capacity * 100;

            // 根据预警类型检查条件是否还满足
            return switch (warning.getWarningType()) {
                case 10 -> currentQuantity <= capacity; // 超容预警：如果当前<=容量，条件不再满足
                case 11 -> usageRate <= 90; // 即将满容预警：如果使用率<=90%，条件不再满足
                case 12 -> usageRate <= 80; // 接近满容预警：如果使用率<=80%，条件不再满足
                default -> true; // 未知类型，标记为已处理
            };

        } catch (Exception e) {
            log.error("【重新检查仓库预警失败】预警ID: {}, 错误: {}", warning.getId(), e.getMessage());
            return false; // 出错时保持原状
        }
    }
    @Override
    public long countAll() {
        return drugWarningMapper.selectCount(new QueryWrapper<DrugWarning>().eq("is_deleted", 0));
    }

    @Override
    public long countUnprocessed() {
        return drugWarningMapper.selectCount(new QueryWrapper<DrugWarning>()
                .eq("is_processed", 0)
                .eq("is_deleted", 0));
    }

    @Override
    public List<WarningTypeCountVO> countByType(boolean onlyUnprocessed) {
        return drugWarningMapper.countByType(onlyUnprocessed);
    }
    /**
     * 从备注中提取仓库ID
     * 备注格式：仓库ID:1,仓库名称:仓库A,容量预警类型:超容
     */
    private Long extractWarehouseIdFromRemark(String remark) {
        if (remark == null || remark.isEmpty()) {
            return null;
        }

        // 解析备注字符串
        String[] parts = remark.split(",");
        for (String part : parts) {
            if (part.startsWith("仓库ID:")) {
                try {
                    return Long.parseLong(part.substring(5)); // 去掉"仓库ID:"前缀
                } catch (NumberFormatException e) {
                    log.warn("【提取仓库ID失败】备注: {}", remark);
                    return null;
                }
            }
        }
        return null;
    }
    /**
     * 每天上午8:00执行一次检查所有预警
     * cron表达式：秒 分 时 日 月 星期（年可选）
     */
    @Scheduled(cron = "0 0 8 * * ?")
    public void scheduledCheckAllWarnings() {
        log.info("【定时任务】开始执行每日预警检查（8:00）");
        try {
            checkAllDrugsWarning();  // 调用已有的批量检查方法
            log.info("【定时任务】每日预警检查执行完毕");
        } catch (Exception e) {
            log.error("【定时任务】每日预警检查执行异常", e);
        }
    }
    @Override
    public void checkWarehouseLowStock(Drug drug, Long warehouseId, Integer oldStock, Integer newStock) {
        // 查询仓库药品库存记录，获取该仓库的安全库存
        WarehouseDrugStock stock = warehouseDrugStockMapper.selectOne(
                new LambdaQueryWrapper<WarehouseDrugStock>()
                        .eq(WarehouseDrugStock::getWarehouseId, warehouseId)
                        .eq(WarehouseDrugStock::getDrugId, drug.getId())
        );
        if (stock == null) return;
        Integer safetyStock = stock.getSafetyStock();
        if (safetyStock == null || safetyStock <= 0) return;

        boolean oldBelow = oldStock <= safetyStock;
        boolean newBelow = newStock <= safetyStock;

        if (!oldBelow && newBelow) {
            createWarehouseWarning(drug, warehouseId, newStock, safetyStock);
        } else if (oldBelow && !newBelow) {
            markWarehouseWarningsAsProcessed(drug.getId(), warehouseId);
        } else if (newBelow && shouldTriggerDailyWarehouseWarning(drug.getId(), warehouseId)) {
            createWarehouseWarning(drug, warehouseId, newStock, safetyStock);
        }
    }
    private void createWarehouseWarning(Drug drug, Long warehouseId, Integer currentStock, Integer safetyStock) {
        // 检查是否已有未处理预警
        LambdaQueryWrapper<DrugWarning> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(DrugWarning::getDrugId, drug.getId())
                .eq(DrugWarning::getWarehouseId, warehouseId)
                .eq(DrugWarning::getWarningType, 13)
                .eq(DrugWarning::getIsProcessed, 0)
                .eq(DrugWarning::getIsDeleted, 0);  // 修正：之前重复 eq(IsProcessed,0) 已改为 eq(IsDeleted,0)

        if (drugWarningMapper.selectCount(wrapper) > 0) return;

        DrugWarning warning = new DrugWarning();
        warning.setDrugId(drug.getId());
        warning.setWarehouseId(warehouseId);
        warning.setWarningType((byte) 13);
        warning.setWarningMsg(String.format("【仓库低库存】药品【%s（%s）】在仓库ID:%d 当前库存%d低于安全库存%d，请及时补货或调拨",
                drug.getName(), drug.getDrugCode(), warehouseId, currentStock, safetyStock));
        warning.setIsProcessed((byte) 0);
        warning.setIsDeleted((byte) 0);
        drugWarningMapper.insert(warning);
        log.warn("生成仓库低库存预警，药品ID: {}, 仓库ID: {}", drug.getId(), warehouseId);
    }

    private void markWarehouseWarningsAsProcessed(Long drugId, Long warehouseId) {
        LambdaUpdateWrapper<DrugWarning> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(DrugWarning::getDrugId, drugId)
                .eq(DrugWarning::getWarehouseId, warehouseId)
                .eq(DrugWarning::getWarningType, 13)
                .eq(DrugWarning::getIsProcessed, 0)
                .eq(DrugWarning::getIsDeleted, 0)  // 修正：之前重复 eq(IsProcessed,0) 已改为 eq(IsDeleted,0)
                .set(DrugWarning::getIsProcessed, 1)
                .set(DrugWarning::getProcessedTime, LocalDateTime.now());
        drugWarningMapper.update(null, wrapper);
    }

    private boolean shouldTriggerDailyWarehouseWarning(Long drugId, Long warehouseId) {
        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        LambdaQueryWrapper<DrugWarning> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(DrugWarning::getDrugId, drugId)
                .eq(DrugWarning::getWarehouseId, warehouseId)
                .eq(DrugWarning::getWarningType, 13)
                .ge(DrugWarning::getWarningTime, todayStart)
                .eq(DrugWarning::getIsProcessed, 0)
                .eq(DrugWarning::getIsDeleted, 0);
        return drugWarningMapper.selectCount(wrapper) == 0;
    }
}