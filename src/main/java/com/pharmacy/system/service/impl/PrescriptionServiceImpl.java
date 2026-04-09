// src/main/java/com/pharmacy/system/service/impl/PrescriptionServiceImpl.java
package com.pharmacy.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.pharmacy.system.common.enums.PrescriptionStatus;
import com.pharmacy.system.common.BusinessException;
import com.pharmacy.system.entity.*;
import com.pharmacy.system.entity.dto.CreatePrescriptionDTO;
import com.pharmacy.system.entity.dto.CreatePrescriptionDetailDTO;
import com.pharmacy.system.entity.dto.DrugBatchDTO;
import com.pharmacy.system.entity.vo.DailyPrescriptionCountVO;
import com.pharmacy.system.exception.PrescriptionException;
import com.pharmacy.system.mapper.PrescriptionMapper;
import com.pharmacy.system.service.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class PrescriptionServiceImpl extends ServiceImpl<PrescriptionMapper, Prescription>
        implements PrescriptionService {

    private final PrescriptionDetailService prescriptionDetailService;
    private final DrugService drugService;
    private final SysUserService sysUserService;
    private final  DrugBatchService drugBatchService;
    private final  PrescriptionMapper prescriptionMapper;
    private final DrugWarningService drugWarningService;
    private final PatientService patientService;
    @Autowired
    private RestTemplate restTemplate;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Prescription createPrescription(CreatePrescriptionDTO dto) {
        log.info("开始创建处方，患者: {}, 医生ID: {}", dto.getPatientName(), dto.getDoctorId());

        try {
            // 1. 验证医生是否存在
            validateDoctor(dto.getDoctorId());

            // 2. 创建处方实体
            Prescription prescription = new Prescription();        // 处理患者信息
            if (dto.getPatientId() != null) {
                // 使用患者表信息
                Patient patient = patientService.getById(dto.getPatientId());
                if (patient == null) {
                    throw new BusinessException("患者不存在");
                }
                prescription.setPatientId(patient.getId());
                prescription.setPatientName(patient.getName());
                prescription.setPatientAge(patient.getAge());
                prescription.setPatientGender(patient.getGender());
                prescription.setAllergyHistory(patient.getAllergyHistory());
                // 其他患者信息（体重、身高）处方中无则保留为null，若需扩展可补充
            } else {
                // 使用手动输入的患者信息
                prescription.setPatientName(dto.getPatientName());
                prescription.setPatientAge(dto.getPatientAge());
                prescription.setPatientGender(dto.getPatientGender());
                prescription.setAllergyHistory(dto.getAllergyHistory());
                // 手动输入时可能没有患者ID
            }

            // 复制其他字段
            prescription.setDoctorId(dto.getDoctorId());
            prescription.setPatientWeight(dto.getPatientWeight());
            prescription.setPatientHeight(dto.getPatientHeight());
            prescription.setDiagnosis(dto.getDiagnosis());
            prescription.setDepartment(dto.getDepartment());
            prescription.setPrescriptionDate(dto.getPrescriptionDate());
            prescription.setValidDays(dto.getValidDays());
            prescription.setRemark(dto.getRemark());

            // 3. 生成处方编号
            String prescriptionNo = generatePrescriptionNo();
            prescription.setPrescriptionNo(prescriptionNo);

            // 4. 设置默认状态
            prescription.setStatus(PrescriptionStatus.PENDING_REVIEW.getCode());
            // 4.5. 设置创建和更新时间
            LocalDateTime now = LocalDateTime.now();
            prescription.setCreatedTime(now);     // 新增
            prescription.setUpdatedTime(now);     // 新增
            // 5. 转换明细
            List<PrescriptionDetail> details = convertDetails(dto.getDetails());
            // ========== 新增：药品冲突检查 ==========
            // 提取药品ID列表
            List<Long> drugIds = details.stream()
                    .map(PrescriptionDetail::getDrugId)
                    .distinct()
                    .collect(Collectors.toList());

            // 调用 Python 服务检查冲突
            List<Map<String, Object>> conflicts = checkDrugConflicts(drugIds);
            if (!conflicts.isEmpty()) {
                // 可选：抛出异常阻止开方，或只记录警告。这里选择抛出异常（严重冲突）
                String conflictMsg = conflicts.stream()
                        .map(c -> c.get("description").toString())
                        .collect(Collectors.joining("；"));
                throw new BusinessException("处方存在药品冲突：" + conflictMsg);
            }
            // ======================================
            // 6. 计算总金额
            BigDecimal totalAmount = validateAndCalculateTotal(details);
            prescription.setTotalAmount(totalAmount);

            // 7. 保存处方主表
            boolean saveSuccess = save(prescription);
            if (!saveSuccess) {
                throw PrescriptionException.createFailed("处方主表保存失败");
            }
            log.info("处方主表保存成功，ID: {}", prescription.getId());

            // 8. 保存处方明细
            savePrescriptionDetails(prescription.getId(), details);

            // 9. 记录日志
            logPrescriptionCreation(prescription, details);

            return prescription;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("创建处方失败", e);
            throw PrescriptionException.createFailed(e.getMessage());
        }
    }

    // 添加一个辅助方法
    private List<PrescriptionDetail> convertDetails(List<CreatePrescriptionDetailDTO> dtoList) {
        LocalDateTime now = LocalDateTime.now();

        return dtoList.stream().map(dto -> {
            PrescriptionDetail detail = new PrescriptionDetail();
            detail.setDrugId(dto.getDrugId());
            detail.setDrugName(dto.getDrugName());
            detail.setSpecification(dto.getSpecification());
            detail.setUnit(dto.getUnit());
            detail.setUnitPrice(dto.getUnitPrice());
            detail.setQuantity(dto.getQuantity());
            detail.setDosage(dto.getDosage());
            detail.setFrequency(dto.getFrequency());
            detail.setUsageMethod(dto.getUsageMethod());
            detail.setDuration(dto.getDuration());
            detail.setTotalDose(dto.getTotalDose());
            detail.setRemark(dto.getRemark());
            detail.setCreatedTime(now);
            return detail;
        }).collect(Collectors.toList());
    }
    /**
     * 调用 Python 服务检查药品冲突
     * @param drugIds 药品ID列表
     * @return 冲突列表，若无冲突则为空列表
     */
    private List<Map<String, Object>> checkDrugConflicts(List<Long> drugIds) {
        String url = "http://localhost:5000/drug-conflict";  // Python 服务地址
        Map<String, List<Long>> requestBody = new HashMap<>();
        requestBody.put("drug_ids", drugIds);

        try {
            // 使用 RestTemplate 发送 POST 请求
            ResponseEntity<Map> response = restTemplate.postForEntity(
                    url,
                    requestBody,
                    Map.class
            );

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                Map<String, Object> body = response.getBody();
                Object conflictsObj = body.get("conflicts");
                if (conflictsObj instanceof List) {
                    return (List<Map<String, Object>>) conflictsObj;
                }
            }
            // 服务返回异常，记录日志并返回空列表（降级）
            log.warn("药品冲突检查服务返回非成功状态: {}", response.getStatusCode());
        } catch (Exception e) {
            // 网络异常、服务不可用等，记录日志并降级
            log.error("调用药品冲突检查服务失败", e);
        }
        return Collections.emptyList();  // 降级：继续开方
    }
    @Override
    public Page<Prescription> pageByCondition(Integer current, Integer size,
                                              String prescriptionNo, String patientName,
                                              Integer status, Long doctorId,
                                              LocalDate startDate, LocalDate endDate) {
        log.info("分页查询处方，条件 - prescriptionNo: {}, patientName: {}, status: {}, doctorId: {}",
                prescriptionNo, patientName, status, doctorId);

        try {
            Page<Prescription> page = new Page<>(current, size);
            LambdaQueryWrapper<Prescription> wrapper = new LambdaQueryWrapper<>();

            // 按创建时间倒序
            wrapper.orderByDesc(Prescription::getCreatedTime);

            // 添加查询条件
            if (prescriptionNo != null && !prescriptionNo.trim().isEmpty()) {
                wrapper.eq(Prescription::getPrescriptionNo, prescriptionNo);
            }

            if (patientName != null && !patientName.trim().isEmpty()) {
                wrapper.like(Prescription::getPatientName, patientName);
            }

            if (status != null) {
                wrapper.eq(Prescription::getStatus, status);
            }

            if (doctorId != null && doctorId > 0) {
                wrapper.eq(Prescription::getDoctorId, doctorId);
            }

            if (startDate != null) {
                wrapper.ge(Prescription::getCreatedTime, startDate.atStartOfDay());
            }

            if (endDate != null) {
                wrapper.le(Prescription::getCreatedTime, endDate.plusDays(1).atStartOfDay());
            }

            Page<Prescription> result = page(page, wrapper);

            // 补充医生和药师信息
            if (!result.getRecords().isEmpty()) {
                enrichPrescriptionInfo(result.getRecords());
            }

            log.info("查询到 {} 条处方记录", result.getTotal());
            return result;
        } catch (Exception e) {
            log.error("查询处方列表失败", e);
            throw PrescriptionException.queryFailed(e.getMessage());
        }
    }

    @Override
    public Prescription getPrescriptionWithDetails(Long id) {
        log.info("查询处方详情，ID: {}", id);

        try {
            if (id == null || id <= 0) {
                throw PrescriptionException.notFound();
            }

            Prescription prescription = getById(id);
            if (prescription == null) {
                throw PrescriptionException.notFound(id);
            }

            // 获取处方明细
            List<PrescriptionDetail> details = prescriptionDetailService.getDetailsByPrescriptionId(id);
            prescription.setDetails(details);

            // 补充人员信息
            enrichPrescriptionInfo(Collections.singletonList(prescription));

            return prescription;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("查询处方详情失败", e);
            throw PrescriptionException.queryFailed(e.getMessage());
        }
    }

    @Override
    public List<PrescriptionDetail> getDetailsByPrescriptionId(Long prescriptionId) {
        return prescriptionDetailService.getDetailsByPrescriptionId(prescriptionId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submitReview(Long id) {
        log.info("提交处方审核，处方ID: {}", id);

        try {
            Prescription prescription = getById(id);
            validatePrescriptionExists(prescription, id);

            // 检查处方状态
            if (!Objects.equals(prescription.getStatus(), PrescriptionStatus.PENDING_REVIEW.getCode())) {
                throw PrescriptionException.statusNotAllowed();
            }

            // 检查处方明细是否为空
            List<PrescriptionDetail> details = getDetailsByPrescriptionId(id);
            if (details == null || details.isEmpty()) {
                throw PrescriptionException.drugListEmpty();
            }

            log.info("处方提交审核成功，处方号: {}", prescription.getPrescriptionNo());
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("提交处方审核失败", e);
            throw PrescriptionException.updateFailed(e.getMessage());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approve(Long id, Long pharmacistId, String remark) {
        log.info("审核通过处方，处方ID: {}, 药师ID: {}", id, pharmacistId);

        try {
            Prescription prescription = getById(id);
            validatePrescriptionExists(prescription, id);

            // 验证状态：必须为待审核
            if (!Objects.equals(prescription.getStatus(), PrescriptionStatus.PENDING_REVIEW.getCode())) {
                throw PrescriptionException.statusNotAllowed();
            }

            // 验证药师是否存在
            validatePharmacist(pharmacistId);

            // 更新审核信息
            prescription.setStatus(PrescriptionStatus.APPROVED.getCode());
            prescription.setAuditPharmacistId(pharmacistId);
            prescription.setAuditTime(LocalDateTime.now());

            if (remark != null && !remark.trim().isEmpty()) {
                String currentRemark = prescription.getRemark() != null ? prescription.getRemark() : "";
                prescription.setRemark(currentRemark + " 审核通过备注: " + remark);
            }

            boolean updateSuccess = updateById(prescription);
            if (!updateSuccess) {
                throw PrescriptionException.updateFailed("审核通过更新失败");
            }

            log.info("处方审核通过成功，处方号: {}", prescription.getPrescriptionNo());
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("审核通过处方失败", e);
            throw PrescriptionException.updateFailed(e.getMessage());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reject(Long id, Long pharmacistId, String reason) {
        log.info("审核驳回处方，处方ID: {}, 药师ID: {}, 原因: {}", id, pharmacistId, reason);

        try {
            Prescription prescription = getById(id);
            validatePrescriptionExists(prescription, id);

            // 验证状态：必须为待审核
            if (!Objects.equals(prescription.getStatus(), PrescriptionStatus.PENDING_REVIEW.getCode())) {
                throw PrescriptionException.statusNotAllowed();
            }

            if (reason == null || reason.trim().isEmpty()) {
                throw new BusinessException(400, "驳回原因不能为空");
            }

            // 验证药师是否存在
            validatePharmacist(pharmacistId);

            // 更新审核信息
            prescription.setStatus(PrescriptionStatus.REJECTED.getCode());
            prescription.setAuditPharmacistId(pharmacistId);
            prescription.setAuditTime(LocalDateTime.now());
            prescription.setRemark("审核驳回原因: " + reason);

            boolean updateSuccess = updateById(prescription);
            if (!updateSuccess) {
                throw PrescriptionException.updateFailed("审核驳回更新失败");
            }

            log.info("处方审核驳回成功，处方号: {}", prescription.getPrescriptionNo());
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("审核驳回处方失败", e);
            throw PrescriptionException.updateFailed(e.getMessage());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void dispense(Long id, Long pharmacistId) {
        log.info("执行发药操作，处方ID: {}, 药师ID: {}", id, pharmacistId);

        try {
            Prescription prescription = getById(id);
            validatePrescriptionExists(prescription, id);

            // 验证状态：必须审核通过
            if (!Objects.equals(prescription.getStatus(), PrescriptionStatus.APPROVED.getCode())) {
                throw PrescriptionException.notApproved();
            }

            // 验证药师是否存在
            validatePharmacist(pharmacistId);

            // 验证库存并扣减（改为支持多个批次）
            List<PrescriptionDetail> details = getDetailsByPrescriptionId(id);
            for (PrescriptionDetail detail : details) {
                Drug drug = drugService.getById(detail.getDrugId());
                if (drug == null) {
                    throw PrescriptionException.drugNotExists(detail.getDrugId());
                }

                // 验证库存总量
                BigDecimal requiredQuantity = detail.getQuantity();
                BigDecimal totalStock = BigDecimal.valueOf(drug.getStockQuantity());

                if (totalStock.compareTo(requiredQuantity) < 0) {
                    // 库存不足预警
                    triggerInventoryWarning(drug, totalStock.intValue(), requiredQuantity.intValue());
                    throw PrescriptionException.insufficientStock(
                            drug.getId(), requiredQuantity, drug.getStockQuantity());
                }

                // 获取所有可用批次（在库且未过期）
                List<DrugBatchDTO> batches = drugBatchService.listByDrugId(drug.getId()).stream()
                        .filter(b -> b.getStatus() == 1) // 在库状态
                        .filter(b -> b.getStockQuantity() > 0)
                        .filter(b -> b.getExpiryDate() == null ||
                                !b.getExpiryDate().isBefore(LocalDate.now())) // 未过期
                        .sorted(Comparator.comparing(DrugBatchDTO::getExpiryDate)) // 按效期升序（先进先出）
                        .collect(Collectors.toList());

                if (batches.isEmpty()) {
                    throw PrescriptionException.insufficientStock(
                            drug.getId(), requiredQuantity, 0);
                }

                // 从多个批次扣减库存
                BigDecimal remainingQuantity = requiredQuantity;
                for (DrugBatchDTO batch : batches) {
                    if (remainingQuantity.compareTo(BigDecimal.ZERO) <= 0) {
                        break;
                    }
                    if (!batch.getDrugId().equals(drug.getId())) {
                        log.warn("批次{}不属于药品{}，跳过", batch.getId(), drug.getId());
                        continue;
                    }
                    // 计算本次从该批次扣减的数量
                    BigDecimal deductQuantity;
                    if (BigDecimal.valueOf(batch.getStockQuantity()).compareTo(remainingQuantity) >= 0) {
                        deductQuantity = remainingQuantity; // 这个批次足够
                    } else {
                        deductQuantity = BigDecimal.valueOf(batch.getStockQuantity()); // 用完这个批次
                    }

                    // 调用批次出库
                    boolean batchOutSuccess = drugBatchService.batchOutStock(
                            batch.getId(),
                            deductQuantity.intValue(),
                            prescription.getPrescriptionNo()
                    );

                    if (!batchOutSuccess) {
                        throw PrescriptionException.updateFailed("批次出库失败");
                    }

                    remainingQuantity = remainingQuantity.subtract(deductQuantity);
                    log.info("从批次{}扣减药品{}库存{}，剩余需要扣减: {}",
                            batch.getId(), drug.getName(), deductQuantity, remainingQuantity);
                }

                // 检查是否扣减足够
                if (remainingQuantity.compareTo(BigDecimal.ZERO) > 0) {
                    BigDecimal actuallyDeducted = requiredQuantity.subtract(remainingQuantity);
                    throw PrescriptionException.insufficientStock(
                            drug.getId(), requiredQuantity,
                            actuallyDeducted.intValue());
                }
                log.info("药品{}扣减完成，总扣减量: {}", drug.getName(), requiredQuantity);
            }

            // 更新发药信息
            prescription.setStatus(PrescriptionStatus.DISPENSED.getCode());
            prescription.setDispensePharmacistId(pharmacistId);
            prescription.setDispenseTime(LocalDateTime.now());

            boolean updatePrescription = updateById(prescription);
            if (!updatePrescription) {
                throw PrescriptionException.updateFailed("更新发药信息失败");
            }

            log.info("发药成功，处方号: {}", prescription.getPrescriptionNo());
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("发药失败", e);
            throw PrescriptionException.updateFailed(e.getMessage());
        }
    }

    /**
     * 触发库存预警
     */
    private void triggerInventoryWarning(Drug drug, Integer oldStock, Integer newStock) {
        try {
            if (drugWarningService != null) {
                drugWarningService.checkInventoryWarning(drug, oldStock, newStock);
            }
        } catch (Exception e) {
            log.warn("触发库存预警失败: {}", e.getMessage());
        }
    }
    /**
     * 选择最早到期的批次（先进先出）
     */
    private DrugBatchDTO selectEarliestBatch(List<DrugBatchDTO> batches, Integer requiredQuantity) {
        // 过滤出库存足够的在库批次
        List<DrugBatchDTO> availableBatches = batches.stream()
                .filter(batch -> batch.getStatus() == 1) // 1-在库
                .filter(batch -> batch.getStockQuantity() >= requiredQuantity)
                .sorted(Comparator.comparing(DrugBatchDTO::getExpiryDate)) // 按效期升序（最早到期在前）
                .collect(Collectors.toList());

        if (availableBatches.isEmpty()) {
            // 如果没有单个批次足够，可能需要从多个批次扣减，这里简化处理
            throw PrescriptionException.insufficientStock(
                    batches.get(0).getDrugId(),
                    BigDecimal.valueOf(requiredQuantity),
                    batches.get(0).getStockQuantity()
            );
        }

        return availableBatches.get(0);
    }
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long id, String reason) {
        log.info("作废处方，处方ID: {}, 原因: {}", id, reason);

        try {
            Prescription prescription = getById(id);
            validatePrescriptionExists(prescription, id);

            // 只有待审核或审核通过的处方可以作废
            Integer status = prescription.getStatus();
            if (!Objects.equals(status, PrescriptionStatus.PENDING_REVIEW.getCode()) &&
                    !Objects.equals(status, PrescriptionStatus.APPROVED.getCode())) {
                throw PrescriptionException.statusNotAllowed();
            }

            if (reason == null || reason.trim().isEmpty()) {
                throw new BusinessException(400, "作废原因不能为空");
            }

            prescription.setStatus(PrescriptionStatus.CANCELED.getCode());
            String currentRemark = prescription.getRemark() != null ? prescription.getRemark() : "";
            prescription.setRemark("处方作废原因: " + reason + "，原备注: " + currentRemark);

            boolean updateSuccess = updateById(prescription);
            if (!updateSuccess) {
                throw PrescriptionException.updateFailed("作废处方失败");
            }

            log.info("处方作废成功，处方号: {}", prescription.getPrescriptionNo());
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("作废处方失败", e);
            throw PrescriptionException.updateFailed(e.getMessage());
        }
    }

    @Override
    public List<Prescription> getPendingReviewList() {
        log.info("获取待审核处方列表");

        try {
            LambdaQueryWrapper<Prescription> wrapper = new LambdaQueryWrapper<>();
            wrapper.eq(Prescription::getStatus, PrescriptionStatus.PENDING_REVIEW.getCode())
                    .orderByAsc(Prescription::getCreatedTime);

            List<Prescription> list = list(wrapper);
            enrichPrescriptionInfo(list);

            log.info("查询到 {} 条待审核处方", list.size());
            return list;
        } catch (Exception e) {
            log.error("获取待审核处方列表失败", e);
            throw PrescriptionException.queryFailed(e.getMessage());
        }
    }

    @Override
    public List<Prescription> getReadyToDispenseList() {
        log.info("获取待发药处方列表");

        try {
            LambdaQueryWrapper<Prescription> wrapper = new LambdaQueryWrapper<>();
            wrapper.eq(Prescription::getStatus, PrescriptionStatus.APPROVED.getCode())
                    .orderByAsc(Prescription::getAuditTime);

            List<Prescription> list = list(wrapper);
            enrichPrescriptionInfo(list);

            log.info("查询到 {} 条待发药处方", list.size());
            return list;
        } catch (Exception e) {
            log.error("获取待发药处方列表失败", e);
            throw PrescriptionException.queryFailed(e.getMessage());
        }
    }

    @Override
    public List<Prescription> getByPatientName(String patientName) {
        log.info("根据患者姓名查询处方，患者: {}", patientName);

        try {
            if (patientName == null || patientName.trim().isEmpty()) {
                return Collections.emptyList();
            }

            LambdaQueryWrapper<Prescription> wrapper = new LambdaQueryWrapper<>();
            wrapper.like(Prescription::getPatientName, patientName)
                    .orderByDesc(Prescription::getCreatedTime);

            List<Prescription> list = list(wrapper);
            enrichPrescriptionInfo(list);

            return list;
        } catch (Exception e) {
            log.error("根据患者姓名查询处方失败", e);
            throw PrescriptionException.queryFailed(e.getMessage());
        }
    }

    @Override
    public List<Prescription> getByDoctorId(Long doctorId) {
        log.info("根据医生ID查询处方，医生ID: {}", doctorId);

        try {
            LambdaQueryWrapper<Prescription> wrapper = new LambdaQueryWrapper<>();
            wrapper.eq(Prescription::getDoctorId, doctorId)
                    .orderByDesc(Prescription::getCreatedTime);

            List<Prescription> list = list(wrapper);
            enrichPrescriptionInfo(list);

            return list;
        } catch (Exception e) {
            log.error("根据医生ID查询处方失败", e);
            throw PrescriptionException.queryFailed(e.getMessage());
        }
    }

    @Override
    public Map<String, Object> countByDateRange(LocalDate startDate, LocalDate endDate) {
        log.info("统计处方数量，时间范围: {} - {}", startDate, endDate);

        try {
            LocalDate today = LocalDate.now();
            LocalDateTime startOfDay = today.atStartOfDay();
            LocalDateTime endOfDay = today.atTime(23, 59, 59);

            Map<String, Object> result = new HashMap<>();

            // 1. 统计总数
            LambdaQueryWrapper<Prescription> wrapper = new LambdaQueryWrapper<>();
            wrapper.ge(Prescription::getCreatedTime, startOfDay)
                    .le(Prescription::getCreatedTime, endOfDay);

            long total = count(wrapper);
            result.put("total", total);
            result.put("date", today.toString());

            // 2. 按状态统计，并列出每个状态的处方号
            Map<Integer, Map<String, Object>> statusMap = new HashMap<>();

            // 按状态分组
            wrapper = new LambdaQueryWrapper<>();
            wrapper.ge(Prescription::getCreatedTime, startOfDay)
                    .le(Prescription::getCreatedTime, endOfDay);

            List<Prescription> todayPrescriptions = list(wrapper);

            // 按状态分组
            Map<Integer, List<Prescription>> groupedByStatus = todayPrescriptions.stream()
                    .collect(Collectors.groupingBy(Prescription::getStatus));

            // 为每个状态创建统计信息
            for (Map.Entry<Integer, List<Prescription>> entry : groupedByStatus.entrySet()) {
                Integer status = entry.getKey();
                List<Prescription> prescriptions = entry.getValue();

                Map<String, Object> stat = new HashMap<>();
                stat.put("count", prescriptions.size());

                // 列出处方号
                List<String> prescriptionNos = prescriptions.stream()
                        .map(Prescription::getPrescriptionNo)
                        .collect(Collectors.toList());
                stat.put("prescriptionNos", prescriptionNos);

                // 可选：列出患者姓名
                List<String> patientNames = prescriptions.stream()
                        .map(Prescription::getPatientName)
                        .distinct()
                        .collect(Collectors.toList());
                stat.put("patients", patientNames);

                // 计算总金额
                BigDecimal totalAmount = prescriptions.stream()
                        .map(Prescription::getTotalAmount)
                        .filter(Objects::nonNull)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                stat.put("totalAmount", totalAmount);

                statusMap.put(status, stat);
            }

            result.put("byStatus", statusMap);

            return result;
        } catch (Exception e) {
            log.error("统计处方数量失败", e);
            throw PrescriptionException.queryFailed(e.getMessage());
        }
    }

    @Override
    public Map<String, Object> countTodayPrescriptions() {
        LocalDate today = LocalDate.now();
        return countByDateRange(today, today);
    }

    @Override
    public void updateTotalAmount(Long prescriptionId) {
        log.info("更新处方总金额，处方ID: {}", prescriptionId);

        try {
            List<PrescriptionDetail> details = getDetailsByPrescriptionId(prescriptionId);
            BigDecimal totalAmount = calculateTotalAmount(details);

            LambdaUpdateWrapper<Prescription> wrapper = new LambdaUpdateWrapper<>();
            wrapper.eq(Prescription::getId, prescriptionId)
                    .set(Prescription::getTotalAmount, totalAmount);

            update(wrapper);
            log.info("处方总金额更新为: {}", totalAmount);
        } catch (Exception e) {
            log.error("更新处方总金额失败", e);
            throw PrescriptionException.updateFailed(e.getMessage());
        }
    }

    @Override
    public boolean canDispense(Long id) {
        log.info("检查处方是否可以发药，处方ID: {}", id);

        try {
            Prescription prescription = getById(id);
            if (prescription == null) {
                return false;
            }

            // 检查状态
            if (!Objects.equals(prescription.getStatus(), PrescriptionStatus.APPROVED.getCode())) {
                return false;
            }

            // 检查库存
            List<PrescriptionDetail> details = getDetailsByPrescriptionId(id);
            for (PrescriptionDetail detail : details) {
                Drug drug = drugService.getById(detail.getDrugId());
                if (drug == null) {
                    return false;
                }

                BigDecimal stock = new BigDecimal(drug.getStockQuantity());
                if (stock.compareTo(detail.getQuantity()) < 0) {
                    return false;
                }
            }

            return true;
        } catch (Exception e) {
            log.error("检查处方是否可以发药失败", e);
            return false;
        }
    }

    @Override
    public BigDecimal getPrescriptionAmount(Long id) {
        log.info("获取处方总金额，处方ID: {}", id);

        try {
            Prescription prescription = getById(id);
            if (prescription == null) {
                return BigDecimal.ZERO;
            }
            return prescription.getTotalAmount() != null ? prescription.getTotalAmount() : BigDecimal.ZERO;
        } catch (Exception e) {
            log.error("获取处方总金额失败", e);
            return BigDecimal.ZERO;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Prescription copyPrescription(Long sourceId) {
        log.info("复制处方，源处方ID: {}", sourceId);

        try {
            // 获取源处方
            Prescription source = getPrescriptionWithDetails(sourceId);
            if (source == null) {
                throw PrescriptionException.notFound(sourceId);
            }

            // 创建新处方
            Prescription newPrescription = new Prescription();
            newPrescription.setDoctorId(source.getDoctorId());
            newPrescription.setPatientName(source.getPatientName());
            newPrescription.setPatientAge(source.getPatientAge());
            newPrescription.setPatientGender(source.getPatientGender());
            newPrescription.setPatientWeight(source.getPatientWeight());
            newPrescription.setPatientHeight(source.getPatientHeight());
            newPrescription.setAllergyHistory(source.getAllergyHistory());
            newPrescription.setDiagnosis(source.getDiagnosis());
            newPrescription.setDepartment(source.getDepartment());
            newPrescription.setPrescriptionDate(LocalDate.now());
            newPrescription.setStatus(PrescriptionStatus.PENDING_REVIEW.getCode());
            newPrescription.setRemark("复制自处方号: " + source.getPrescriptionNo());

            // 复制明细
            List<PrescriptionDetail> newDetails = source.getDetails().stream()
                    .map(detail -> {
                        PrescriptionDetail newDetail = new PrescriptionDetail();
                        // 复制字段
                        newDetail.setDrugId(detail.getDrugId());
                        newDetail.setDrugName(detail.getDrugName());
                        newDetail.setSpecification(detail.getSpecification());
                        newDetail.setUnit(detail.getUnit());
                        newDetail.setUnitPrice(detail.getUnitPrice());
                        newDetail.setQuantity(detail.getQuantity());
                        newDetail.setDosage(detail.getDosage());
                        newDetail.setFrequency(detail.getFrequency());
                        newDetail.setUsageMethod(detail.getUsageMethod());
                        newDetail.setDuration(detail.getDuration());
                        newDetail.setTotalDose(detail.getTotalDose());
                        newDetail.setRemark(detail.getRemark());
                        return newDetail;
                    })
                    .collect(Collectors.toList());

            // =============== 直接复制 createPrescription 的核心逻辑 ===============

            // 1. 验证医生是否存在
            validateDoctor(newPrescription.getDoctorId());

            // 2. 生成处方编号
            String prescriptionNo = generatePrescriptionNo();
            newPrescription.setPrescriptionNo(prescriptionNo);

            // 3. 设置默认状态
            newPrescription.setStatus(PrescriptionStatus.PENDING_REVIEW.getCode());
            newPrescription.setPrescriptionDate(LocalDate.now());

            // 4. 验证药品信息并计算总金额
            BigDecimal totalAmount = validateAndCalculateTotal(newDetails);
            newPrescription.setTotalAmount(totalAmount);

            // 5. 保存处方主表
            boolean saveSuccess = save(newPrescription);
            if (!saveSuccess) {
                throw PrescriptionException.createFailed("处方主表保存失败");
            }
            log.info("处方主表保存成功，ID: {}", newPrescription.getId());

            // 6. 保存处方明细
            savePrescriptionDetails(newPrescription.getId(), newDetails);

            // 7. 记录日志
            logPrescriptionCreation(newPrescription, newDetails);

            return newPrescription;

        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("复制处方失败", e);
            throw PrescriptionException.createFailed(e.getMessage());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchUpdateStatus(List<Long> ids, Integer status) {
        log.info("批量更新处方状态，处方IDs: {}, 新状态: {}", ids, status);

        try {
            if (ids == null || ids.isEmpty()) {
                return;
            }

            // 验证状态值
            PrescriptionStatus prescriptionStatus = PrescriptionStatus.getByCode(status);
            if (prescriptionStatus == null) {
                throw PrescriptionException.invalidStatus();
            }

            LambdaUpdateWrapper<Prescription> wrapper = new LambdaUpdateWrapper<>();
            wrapper.in(Prescription::getId, ids)
                    .set(Prescription::getStatus, status)
                    .set(Prescription::getUpdatedTime, LocalDateTime.now());

            update(wrapper);
            log.info("批量更新完成，共更新 {} 条记录", ids.size());
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("批量更新处方状态失败", e);
            throw PrescriptionException.updateFailed(e.getMessage());
        }
    }

    @Override
    public List<Long> getDrugIdsByPrescription(Long prescriptionId) {
        return prescriptionDetailService.getDrugIdsByPrescriptionId(prescriptionId);
    }

    @Override
    public Map<Integer, Long> countByStatus() {
        log.info("按状态统计处方数量");

        try {
            List<Prescription> all = list();
            return all.stream()
                    .collect(Collectors.groupingBy(Prescription::getStatus, Collectors.counting()));
        } catch (Exception e) {
            log.error("按状态统计处方数量失败", e);
            throw PrescriptionException.queryFailed(e.getMessage());
        }
    }

    // ========== 私有方法 ==========

    private void validatePrescriptionExists(Prescription prescription, Long id) {
        if (prescription == null) {
            throw PrescriptionException.notFound(id);
        }
    }

    private void validateDoctor(Long doctorId) {
        if (doctorId == null || doctorId <= 0) {
            throw new BusinessException(400, "医生ID无效");
        }

        SysUser doctor = sysUserService.getById(doctorId);
        // 允许管理员（roleId=1）或医生（roleId=2）
        if (doctor == null || !(Objects.equals(doctor.getRoleId(), 2L) || Objects.equals(doctor.getRoleId(), 1L))) {
            throw new BusinessException(400, "医生不存在或无权限");
        }
    }

    private void validatePharmacist(Long pharmacistId) {
        if (pharmacistId == null || pharmacistId <= 0) {
            throw new BusinessException(400, "药师ID无效");
        }

        SysUser pharmacist = sysUserService.getById(pharmacistId);
        // 允许管理员(1)或药师(3)
        if (pharmacist == null ||
                !(Objects.equals(pharmacist.getRoleId(), 1L) || Objects.equals(pharmacist.getRoleId(), 3L))) {
            throw new BusinessException(400, "当前用户无审核权限（需为管理员或药师）");
        }
    }

    private String generatePrescriptionNo() {
        String datePart = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));

        // 查询当天已生成的处方数量
        LocalDateTime startOfDay = LocalDate.now().atStartOfDay();
        LocalDateTime endOfDay = LocalDate.now().plusDays(1).atStartOfDay();

        LambdaQueryWrapper<Prescription> wrapper = new LambdaQueryWrapper<>();
        wrapper.between(Prescription::getCreatedTime, startOfDay, endOfDay);
        long count = count(wrapper);

        // 生成序列号: 4位数字，从0001开始
        String seqPart = String.format("%04d", count + 1);
        return datePart + seqPart;
    }
    // 在PrescriptionServiceImpl.java中修改库存检查代码
    private void validateStock(Drug drug, PrescriptionDetail detail) {
        if (drug == null) {
            throw PrescriptionException.drugNotExists(detail.getDrugId());
        }

        BigDecimal stock = BigDecimal.valueOf(drug.getStockQuantity());
        if (stock.compareTo(detail.getQuantity()) < 0) {
            // 现在可以使用修复后的方法了
            throw PrescriptionException.insufficientStock(
                    drug.getId(), detail.getQuantity(), drug.getStockQuantity());
        }
    }

    private BigDecimal validateAndCalculateTotal(List<PrescriptionDetail> details) {
        if (details == null || details.isEmpty()) {
            throw PrescriptionException.drugListEmpty();
        }

        BigDecimal total = BigDecimal.ZERO;
        for (PrescriptionDetail detail : details) {
            // 验证药品是否存在
            Drug drug = drugService.getById(detail.getDrugId());
            if (drug == null) {
                throw PrescriptionException.drugNotExists(detail.getDrugId());
            }

            // 验证库存
            validateStock(drug, detail);

            // 验证单价
            if (detail.getUnitPrice() == null || detail.getUnitPrice().compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException(400, "药品单价无效: " + drug.getName());
            }

            // 验证数量
            if (detail.getQuantity() == null || detail.getQuantity().compareTo(BigDecimal.ZERO) <= 0) {
                throw PrescriptionException.invalidQuantity();
            }

            // 设置药品信息
            detail.setDrugName(drug.getName());
            detail.setSpecification(drug.getSpecification());
            detail.setUnit(drug.getUnit());

            // 计算金额
            BigDecimal itemAmount = detail.getUnitPrice().multiply(detail.getQuantity());
            total = total.add(itemAmount);
        }

        return total.setScale(2, RoundingMode.HALF_UP);
    }

    private void savePrescriptionDetails(Long prescriptionId, List<PrescriptionDetail> details) {
        LocalDateTime now = LocalDateTime.now(); // 获取当前时间
        for (int i = 0; i < details.size(); i++) {
            PrescriptionDetail detail = details.get(i);
            detail.setPrescriptionId(prescriptionId);
            detail.setSortOrder(i);
            detail.setCreatedTime(now);
        }

        boolean saveSuccess = prescriptionDetailService.saveBatch(details);
        if (!saveSuccess) {
            throw PrescriptionException.createFailed("处方明细保存失败");
        }
        log.info("保存处方明细成功，共 {} 条", details.size());
    }

    private void logPrescriptionCreation(Prescription prescription, List<PrescriptionDetail> details) {
        log.info("处方创建成功，处方号: {}, 患者: {}, 药品数: {}, 总金额: {}",
                prescription.getPrescriptionNo(),
                prescription.getPatientName(),
                details.size(),
                prescription.getTotalAmount());
    }

    private void enrichPrescriptionInfo(List<Prescription> prescriptions) {
        if (prescriptions == null || prescriptions.isEmpty()) {
            return;
        }

        // 收集所有用户ID
        Set<Long> userIds = new HashSet<>();
        for (Prescription prescription : prescriptions) {
            if (prescription.getDoctorId() != null) {
                userIds.add(prescription.getDoctorId());
            }
            if (prescription.getAuditPharmacistId() != null) {
                userIds.add(prescription.getAuditPharmacistId());
            }
            if (prescription.getDispensePharmacistId() != null) {
                userIds.add(prescription.getDispensePharmacistId());
            }
        }

        // 批量查询用户信息
        Map<Long, SysUser> userMap = sysUserService.listByIds(userIds).stream()
                .collect(Collectors.toMap(SysUser::getId, user -> user));

        // 设置用户姓名
        for (Prescription prescription : prescriptions) {
            if (prescription.getDoctorId() != null) {
                SysUser doctor = userMap.get(prescription.getDoctorId());
                if (doctor != null) {
                    prescription.setDoctorName(doctor.getRealName());
                }
            }
            if (prescription.getAuditPharmacistId() != null) {
                SysUser pharmacist = userMap.get(prescription.getAuditPharmacistId());
                if (pharmacist != null) {
                    prescription.setAuditPharmacistName(pharmacist.getRealName());
                }
            }
            if (prescription.getDispensePharmacistId() != null) {
                SysUser pharmacist = userMap.get(prescription.getDispensePharmacistId());
                if (pharmacist != null) {
                    prescription.setDispensePharmacistName(pharmacist.getRealName());
                }
            }
        }
    }
    @Override
    public long countToday() {
        return prescriptionMapper.selectCount(new QueryWrapper<Prescription>()
                .apply("DATE(created_time) = CURDATE()"));
    }

    @Override
    public List<DailyPrescriptionCountVO> getDailyPrescriptionCount(int days, List<Integer> statusList) {
        return prescriptionMapper.selectDailyCount(days, statusList);
    }
    private BigDecimal calculateTotalAmount(List<PrescriptionDetail> details) {
        if (details == null || details.isEmpty()) {
            return BigDecimal.ZERO;
        }

        return details.stream()
                .map(detail -> detail.getUnitPrice().multiply(detail.getQuantity()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }
}