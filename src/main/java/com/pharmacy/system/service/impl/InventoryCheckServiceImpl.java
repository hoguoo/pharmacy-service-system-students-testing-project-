package com.pharmacy.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.pharmacy.system.common.BusinessException;
import com.pharmacy.system.entity.*;
import com.pharmacy.system.entity.dto.InventoryCheckCreateDTO;
import com.pharmacy.system.entity.dto.UpdateCheckDetailDTO;
import com.pharmacy.system.entity.vo.InventoryCheckDetailVO;
import com.pharmacy.system.entity.vo.InventoryCheckVO;
import com.pharmacy.system.mapper.*;
import com.pharmacy.system.service.DrugBatchService;
import com.pharmacy.system.service.InventoryCheckService;
import com.pharmacy.system.service.WarehouseService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryCheckServiceImpl extends ServiceImpl<InventoryCheckMapper, InventoryCheck>
        implements InventoryCheckService {

    private final InventoryCheckDetailMapper detailMapper;
    private final WarehouseDrugStockMapper warehouseDrugStockMapper;
    private final DrugMapper drugMapper;
    private final DrugBatchMapper drugBatchMapper;
    private final WarehouseMapper warehouseMapper;
    private final InventoryMovementMapper inventoryMovementMapper;
    private final DrugBatchService drugBatchService;
    private final WarehouseService warehouseService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public InventoryCheckVO createCheck(InventoryCheckCreateDTO dto, Long operatorId, String operatorName) {
        Warehouse warehouse = warehouseMapper.selectById(dto.getWarehouseId());
        if (warehouse == null || warehouse.getIsDeleted() == 1) {
            throw new BusinessException("仓库不存在");
        }
        String checkNo = generateCheckNo();
        InventoryCheck check = new InventoryCheck();
        check.setCheckNo(checkNo);
        check.setWarehouseId(dto.getWarehouseId());
        check.setStatus(1);
        check.setOperatorId(operatorId);
        check.setOperatorName(operatorName);
        check.setRemark(dto.getRemark());
        check.setIsDeleted(0);
        check.setVersion(1);
        save(check);

        // 抓取当前仓库所有药品库存（按药品汇总,支持按批次盘点）
        LambdaQueryWrapper<DrugBatch> batchWrapper = new LambdaQueryWrapper<>();
        batchWrapper.eq(DrugBatch::getWarehouseId, dto.getWarehouseId())
                .eq(DrugBatch::getIsDeleted, 0)
                .eq(DrugBatch::getStatus, 1);  // 只盘点在库批次
        if (dto.getBatchIds() != null && !dto.getBatchIds().isEmpty()) {
            batchWrapper.in(DrugBatch::getId, dto.getBatchIds());
        }
        List<DrugBatch> batches = drugBatchMapper.selectList(batchWrapper);

        for (DrugBatch batch : batches) {
            InventoryCheckDetail detail = new InventoryCheckDetail();
            detail.setCheckId(check.getId());
            detail.setDrugId(batch.getDrugId());
            detail.setBatchId(batch.getId());           // ✅ 关联批次
            detail.setBookQuantity(batch.getStockQuantity());  // ✅ 批次当前库存
            detailMapper.insert(detail);
        }

        return getCheckDetail(check.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateCheckDetails(Long checkId, List<UpdateCheckDetailDTO> items) {
        InventoryCheck check = getById(checkId);
        if (check == null || check.getStatus() != 1) {
            throw new BusinessException("盘点单状态不可编辑");
        }
        for (UpdateCheckDetailDTO item : items) {
            // ========== 添加乐观锁重试 ==========
            int maxRetries = 3;
            for (int attempt = 0; attempt < maxRetries; attempt++) {
                InventoryCheckDetail detail = detailMapper.selectById(item.getDetailId());
                if (detail == null || !detail.getCheckId().equals(checkId)) {
                    throw new BusinessException("明细不存在或不属于该盘点单");
                }
                detail.setActualQuantity(item.getActualQuantity());
                try {
                    if (detailMapper.updateById(detail) > 0) {
                        break; // 更新成功
                    }
                } catch (OptimisticLockingFailureException e) {
                    // 版本冲突
                    if (attempt == maxRetries - 1) {
                        throw new BusinessException("明细数据已被他人修改，请刷新后重试");
                    }
                    continue;
                }
                // 非乐观锁异常但更新失败（如受影响行数为0），检查版本
                InventoryCheckDetail fresh = detailMapper.selectById(item.getDetailId());
                if (fresh != null && !fresh.getVersion().equals(detail.getVersion())) {
                    if (attempt == maxRetries - 1) {
                        throw new BusinessException("明细数据已被他人修改，请刷新后重试");
                    }
                    continue;
                }
                throw new BusinessException("录入实盘数量失败");
            }
            // ====================================
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void completeCheck(Long checkId) {
        InventoryCheck check = getById(checkId);
        if (check == null || check.getStatus() != 1) {
            throw new BusinessException("盘点单状态不能完成");
        }
        List<InventoryCheckDetail> details = detailMapper.selectList(
                new LambdaQueryWrapper<InventoryCheckDetail>().eq(InventoryCheckDetail::getCheckId, checkId));
        for (InventoryCheckDetail detail : details) {
            if (detail.getActualQuantity() == null) {
                throw new BusinessException("存在未录入实盘数量的明细");
            }
            // ========== 添加乐观锁重试 ==========
            int maxRetries = 3;
            for (int attempt = 0; attempt < maxRetries; attempt++) {
                InventoryCheckDetail latestDetail = detailMapper.selectById(detail.getId());
                if (latestDetail == null) {
                    throw new BusinessException("明细不存在");
                }
                if (latestDetail.getActualQuantity() == null) {
                    throw new BusinessException("存在未录入实盘数量的明细");
                }
                latestDetail.setDifference(latestDetail.getActualQuantity() - latestDetail.getBookQuantity());
                try {
                    if (detailMapper.updateById(latestDetail) > 0) {
                        detail = latestDetail; // 更新成功，更新引用以便后续可能需要
                        break;
                    }
                } catch (OptimisticLockingFailureException e) {
                    if (attempt == maxRetries - 1) {
                        throw new BusinessException("明细数据已被他人修改，请刷新后重试");
                    }
                    continue;
                }
                // 检查版本冲突
                InventoryCheckDetail freshCheck = detailMapper.selectById(detail.getId());
                if (freshCheck != null && !freshCheck.getVersion().equals(latestDetail.getVersion())) {
                    if (attempt == maxRetries - 1) {
                        throw new BusinessException("明细数据已被他人修改，请刷新后重试");
                    }
                    continue;
                }
                throw new BusinessException("计算盘点差异失败");
            }
            // ====================================
        }
        check.setStatus(2);
        try {
            updateById(check);
        } catch (OptimisticLockingFailureException e) {
            throw new BusinessException("盘点单已被他人修改，请刷新后重试");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approveCheck(Long checkId) {
        InventoryCheck check = getById(checkId);
        if (check == null || check.getStatus() != 2) {
            throw new BusinessException("盘点单状态不能审核");
        }
        List<InventoryCheckDetail> details = detailMapper.selectList(
                new LambdaQueryWrapper<InventoryCheckDetail>().eq(InventoryCheckDetail::getCheckId, checkId));
        for (InventoryCheckDetail detail : details) {
            int diff = detail.getDifference();
            if (diff == 0) continue;

            // 更新 warehouse_drug_stock
            LambdaUpdateWrapper<WarehouseDrugStock> updateWrapper = new LambdaUpdateWrapper<>();
            updateWrapper.eq(WarehouseDrugStock::getWarehouseId, check.getWarehouseId())
                    .eq(WarehouseDrugStock::getDrugId, detail.getDrugId())
                    .setSql("stock_quantity = stock_quantity + " + diff);
            warehouseDrugStockMapper.update(null, updateWrapper);

            // 记录库存变动
            InventoryMovement movement = new InventoryMovement();
            movement.setMovementType(diff > 0 ? "IN" : "OUT");
            movement.setQty(Math.abs(diff));
            movement.setBatchId(detail.getBatchId());
            movement.setFromWarehouseId(diff < 0 ? check.getWarehouseId() : null);
            movement.setToWarehouseId(diff > 0 ? check.getWarehouseId() : null);
            movement.setReason("库存盘点调整");
            movement.setPrescriptionNo(null);
            movement.setMovementDate(LocalDateTime.now());
            movement.setRemarks("盘点单号: " + check.getCheckNo() + ", 药品ID: " + detail.getDrugId());
            inventoryMovementMapper.insert(movement);

            // 更新 drug_batch 表库存
            LambdaUpdateWrapper<DrugBatch> batchUpdate = new LambdaUpdateWrapper<>();
            batchUpdate.eq(DrugBatch::getId, detail.getBatchId())
                    .setSql("stock_quantity = stock_quantity + " + diff);
            drugBatchMapper.update(null, batchUpdate);
        }

        check.setStatus(3);
        try {
            updateById(check);
        } catch (OptimisticLockingFailureException e) {
            throw new BusinessException("盘点单已被他人修改，审核失败，请刷新后重试");
        }
    }

    @Override
    public InventoryCheckVO getCheckDetail(Long checkId) {
        InventoryCheck check = getById(checkId);
        if (check == null) throw new BusinessException("盘点单不存在");
        InventoryCheckVO vo = new InventoryCheckVO();
        BeanUtils.copyProperties(check, vo);
        vo.setStatusDesc(switch (check.getStatus()) {
            case 1 -> "进行中";
            case 2 -> "已完成";
            case 3 -> "已审核";
            default -> "未知";
        });
        Warehouse warehouse = warehouseMapper.selectById(check.getWarehouseId());
        vo.setWarehouseName(warehouse != null ? warehouse.getWarehouseName() : "");

        List<InventoryCheckDetail> details = detailMapper.selectList(
                new LambdaQueryWrapper<InventoryCheckDetail>().eq(InventoryCheckDetail::getCheckId, checkId));
        List<InventoryCheckDetailVO> detailVOs = details.stream().map(d -> {
            InventoryCheckDetailVO dvo = new InventoryCheckDetailVO();
            BeanUtils.copyProperties(d, dvo);
            Drug drug = drugMapper.selectById(d.getDrugId());
            if (drug != null) {
                dvo.setDrugName(drug.getName());
                dvo.setDrugCode(drug.getDrugCode());
            }
            if (d.getBatchId() != null) {
                DrugBatch batch = drugBatchMapper.selectById(d.getBatchId());
                if (batch != null) dvo.setBatchNumber(batch.getBatchNumber());
            }
            return dvo;
        }).collect(Collectors.toList());
        vo.setDetails(detailVOs);
        return vo;
    }

    @Override
    public IPage<InventoryCheckVO> pageQuery(Page<InventoryCheck> page, Long warehouseId, Integer status) {
        LambdaQueryWrapper<InventoryCheck> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(warehouseId != null, InventoryCheck::getWarehouseId, warehouseId)
                .eq(status != null, InventoryCheck::getStatus, status)
                .orderByDesc(InventoryCheck::getCreateTime);
        IPage<InventoryCheck> checkPage = page(page, wrapper);
        return checkPage.convert(this::convertToVO);
    }

    private InventoryCheckVO convertToVO(InventoryCheck check) {
        InventoryCheckVO vo = new InventoryCheckVO();
        BeanUtils.copyProperties(check, vo);
        vo.setStatusDesc(switch (check.getStatus()) {
            case 1 -> "进行中";
            case 2 -> "已完成";
            case 3 -> "已审核";
            default -> "未知";
        });
        Warehouse warehouse = warehouseMapper.selectById(check.getWarehouseId());
        vo.setWarehouseName(warehouse != null ? warehouse.getWarehouseName() : "");
        return vo;
    }

    private String generateCheckNo() {
        String dateStr = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        String prefix = "INV" + dateStr;
        LambdaQueryWrapper<InventoryCheck> wrapper = new LambdaQueryWrapper<>();
        wrapper.likeRight(InventoryCheck::getCheckNo, prefix)
                .orderByDesc(InventoryCheck::getCheckNo)
                .last("LIMIT 1");
        InventoryCheck last = getOne(wrapper);
        int seq = 1;
        if (last != null) {
            String lastNo = last.getCheckNo();
            String seqStr = lastNo.substring(prefix.length());
            try {
                seq = Integer.parseInt(seqStr) + 1;
            } catch (NumberFormatException e) {
                log.warn("解析盘点单号序列异常: {}", lastNo);
            }
        }
        return prefix + String.format("%04d", seq);
    }
}