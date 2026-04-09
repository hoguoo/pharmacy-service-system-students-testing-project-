// src/main/java/com/pharmacy/system/service/impl/PrescriptionDetailServiceImpl.java
package com.pharmacy.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.pharmacy.system.common.BusinessException;
import com.pharmacy.system.exception.PrescriptionException;
import com.pharmacy.system.entity.PrescriptionDetail;
import com.pharmacy.system.mapper.PrescriptionDetailMapper;
import com.pharmacy.system.service.PrescriptionDetailService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
public class PrescriptionDetailServiceImpl
        extends ServiceImpl<PrescriptionDetailMapper, PrescriptionDetail>
        implements PrescriptionDetailService {

    @Override
    public List<PrescriptionDetail> getDetailsByPrescriptionId(Long prescriptionId) {
        try {
        log.debug("根据处方ID查询明细，处方ID: {}", prescriptionId);

        if (prescriptionId == null || prescriptionId <= 0) {
            log.warn("无效的处方ID: {}", prescriptionId);
            throw PrescriptionException.notFound(prescriptionId);
        }

        LambdaQueryWrapper<PrescriptionDetail> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(PrescriptionDetail::getPrescriptionId, prescriptionId)
                .orderByAsc(PrescriptionDetail::getSortOrder);

            List<PrescriptionDetail> details = list(wrapper);
            log.info("查询到 {} 条处方明细，处方ID: {}", details.size(), prescriptionId);
            return details;

        } catch (PrescriptionException e) {
            log.error("处方异常: 查询明细失败，处方ID: {}", prescriptionId, e);
            throw e;
        } catch (Exception e) {
            log.error("系统异常: 查询处方明细失败，处方ID: {}", prescriptionId, e);
            throw new BusinessException(500, "查询处方明细失败: " + e.getMessage());
        }
    }

    @Override
    public List<PrescriptionDetail> getDetailsByDrugId(Long drugId) {
        try {
            log.debug("根据药品ID查询处方明细，药品ID: {}", drugId);

            if (drugId == null || drugId <= 0) {
                log.warn("无效的药品ID: {}", drugId);
                throw new BusinessException(400, "药品ID无效");
            }

            LambdaQueryWrapper<PrescriptionDetail> wrapper = new LambdaQueryWrapper<>();
            wrapper.eq(PrescriptionDetail::getDrugId, drugId)
                    .orderByDesc(PrescriptionDetail::getCreatedTime);

            List<PrescriptionDetail> details = list(wrapper);
            log.info("查询到 {} 条包含药品ID: {} 的处方明细", details.size(), drugId);
            return details;

        } catch (BusinessException e) {
            log.error("业务异常: 查询药品处方明细失败，药品ID: {}", drugId, e);
            throw e;
        } catch (Exception e) {
            log.error("系统异常: 查询药品处方明细失败，药品ID: {}", drugId, e);
            throw new BusinessException(500, "查询药品处方明细失败: " + e.getMessage());
        }
    }


    @Override
    public List<Long> getDrugIdsByPrescriptionId(Long prescriptionId) {
        try {
            log.debug("获取处方中的药品ID列表，处方ID: {}", prescriptionId);

            if (prescriptionId == null || prescriptionId <= 0) {
                log.warn("无效的处方ID: {}", prescriptionId);
                throw PrescriptionException.invalidPrescriptionId();
            }

            // 使用lambdaQuery()的函数式查询
            List<Long> drugIds = lambdaQuery()
                    .select(PrescriptionDetail::getDrugId)
                    .eq(PrescriptionDetail::getPrescriptionId, prescriptionId)
                    .list()
                    .stream()
                    .map(PrescriptionDetail::getDrugId)
                    .distinct()
                    .collect(Collectors.toList());

            log.info("处方ID: {} 包含 {} 种药品", prescriptionId, drugIds.size());
            return drugIds;

        } catch (PrescriptionException e) {
            log.error("处方异常: 获取药品ID列表失败，处方ID: {}", prescriptionId, e);
            throw e;
        } catch (Exception e) {
            log.error("系统异常: 获取药品ID列表失败，处方ID: {}", prescriptionId, e);
            throw new BusinessException(500, "获取处方药品ID列表失败: " + e.getMessage());
        }
    }


    @Override
    public BigDecimal getTotalQuantityByDrugAndDate(Long drugId, LocalDate date) {
        try {
            log.debug("统计药品某日总用量，药品ID: {}, 日期: {}", drugId, date);

            if (drugId == null || drugId <= 0) {
                log.warn("无效的药品ID: {}", drugId);
                throw PrescriptionException.invalidDrugId();
            }

            if (date == null) {
                date = LocalDate.now();
                log.info("未指定日期，使用当前日期: {}", date);
            }

            LocalDateTime startOfDay = date.atStartOfDay();
            LocalDateTime endOfDay = date.plusDays(1).atStartOfDay();

            log.debug("统计时间范围: {} - {}", startOfDay, endOfDay);

            // 查询该药品在指定日期内的总用量
            BigDecimal totalQuantity = lambdaQuery()
                    .select(PrescriptionDetail::getQuantity)
                    .eq(PrescriptionDetail::getDrugId, drugId)
                    .apply("prescription_id IN (SELECT id FROM prescription WHERE prescription_date = {0})", date)
                    .list()
                    .stream()
                    .map(PrescriptionDetail::getQuantity)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            log.info("药品ID: {} 在日期: {} 的总用量: {}", drugId, date, totalQuantity);
            return totalQuantity;

        } catch (PrescriptionException e) {
            log.error("处方异常: 统计药品用量失败，药品ID: {}, 日期: {}", drugId, date, e);
            throw e;
        } catch (Exception e) {
            log.error("系统异常: 统计药品用量失败，药品ID: {}, 日期: {}", drugId, date, e);
            throw new BusinessException(500, "统计药品用量失败: " + e.getMessage());
        }
    }


    /**
     * 验证处方明细
     */
    private void validatePrescriptionDetail(PrescriptionDetail detail) {
        if (detail == null) {
            throw new BusinessException(400, "处方明细不能为空");
        }

        if (detail.getPrescriptionId() == null || detail.getPrescriptionId() <= 0) {
            throw new BusinessException(400, "处方ID无效");
        }

        if (detail.getDrugId() == null || detail.getDrugId() <= 0) {
            throw new BusinessException(400, "药品ID无效");
        }

        if (detail.getQuantity() == null || detail.getQuantity().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(400, "药品数量必须大于0");
        }

        if (detail.getUnitPrice() == null || detail.getUnitPrice().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(400, "药品单价无效");
        }
    }
}