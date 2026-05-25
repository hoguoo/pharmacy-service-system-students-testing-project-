// src/main/java/com/pharmacy/system/controller/PrescriptionController.java
package com.pharmacy.system.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pharmacy.system.common.Result;
import com.pharmacy.system.common.utils.SecurityUtil;
import com.pharmacy.system.entity.Prescription;
import com.pharmacy.system.entity.PrescriptionDetail;
import com.pharmacy.system.entity.dto.PrescriptionReturnDTO;
import com.pharmacy.system.service.PrescriptionService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import jakarta.validation.Valid;
import com.pharmacy.system.entity.dto.CreatePrescriptionDTO;
import com.pharmacy.system.entity.dto.CreatePrescriptionDetailDTO;
import org.springframework.beans.BeanUtils;
import java.util.stream.Collectors;
@Slf4j
@Validated
@RestController
@RequestMapping("/api/prescription")
@RequiredArgsConstructor
public class PrescriptionController {

    private final PrescriptionService prescriptionService;

    /**
     * 开具处方
     */
    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
    public Result<Prescription> create(@Valid @RequestBody CreatePrescriptionDTO request) {
        log.info("开具处方，患者: {}, 医生ID: {}", request.getPatientName(), request.getDoctorId());

        // 直接调用Service
        Prescription saved = prescriptionService.createPrescription(request);
        return Result.success("处方开具成功", saved);
    }

    /**
     * 分页查询处方列表
     */
    @GetMapping("/page")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
    public Result<Page<Prescription>> page(
            @RequestParam(defaultValue = "1") Integer current,
            @RequestParam(defaultValue = "10") Integer size,
            @RequestParam(required = false) String prescriptionNo,
            @RequestParam(required = false) String patientName,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Long doctorId,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate endDate) {

        log.info("分页查询处方，参数: current={}, size={}, prescriptionNo={}, patientName={}, status={}",
                current, size, prescriptionNo, patientName, status);

        Page<Prescription> page = prescriptionService.pageByCondition(
                current, size, prescriptionNo, patientName, status, doctorId, startDate, endDate
        );
        return Result.success(page);
    }

    /**
     * 根据ID查询处方详情
     */
    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
    public Result<Prescription> getById(@PathVariable Long id) {
        log.info("查询处方详情，ID: {}", id);
        Prescription prescription = prescriptionService.getPrescriptionWithDetails(id);
        return Result.success(prescription);
    }

    /**
     * 获取处方明细列表
     */
//    @GetMapping("/{id}/details")
  //  @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
   // public Result<List<PrescriptionDetail>> getDetails(@PathVariable Long id) {
     //   log.info("获取处方明细，处方ID: {}", id);
       // List<PrescriptionDetail> details = prescriptionService.getDetailsByPrescriptionId(id);
        //return Result.success(details);
  //  }

//    /**
//     * 提交处方审核
//     */
//    @PostMapping("/{id}/submit-review")
//    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
//    public Result<Void> submitReview(@PathVariable Long id) {
//        log.info("提交处方审核，处方ID: {}", id);
//        prescriptionService.submitReview(id);
//        return new Result<>(400,"处方已提交审核",null);
//    }
//
//    /**
//     * 审核处方（通过）
//     */
//    @PostMapping("/{id}/approve")
//    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
//    public Result<Void> approve(@PathVariable Long id,
//                                @RequestParam Long pharmacistId,
//                                @RequestParam(required = false) String remark) {
//        log.info("审核通过处方，处方ID: {}, 药师ID: {}", id, pharmacistId);
//        prescriptionService.approve(id, pharmacistId, remark);
//        return new Result<>(200, "处方审核通过", null);
//    }
//
//    /**
//     * 审核处方（驳回）
//     */
//    @PostMapping("/{id}/reject")
//    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
//    public Result<Void> reject(@PathVariable Long id,
//                               @RequestParam Long pharmacistId,
//                               @RequestParam String reason) {
//        log.info("审核驳回处方，处方ID: {}, 药师ID: {}, 原因: {}", id, pharmacistId, reason);
//        prescriptionService.reject(id, pharmacistId, reason);
//        return new Result<>(200, "处方已驳回", null);
//    }

    /**
     *
     * 改变处方状态（action类型:提交submit，审核通过approve，审核驳回reject）
     */
    @PostMapping("/{id}/review")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER') or hasRole('DOCTOR')")
    public Result<Void> review(@PathVariable Long id,
                               @RequestParam String action,
                               @RequestParam(required = false) Long pharmacistId,
                               @RequestParam(required = false) String reason) {
        log.info("处方审核操作，处方ID: {}, action: {}", id, action);
        switch (action) {
            case "submit":
                prescriptionService.submitReview(id);
                break;
            case "approve":
                if (pharmacistId == null) return Result.fail("药师ID不能为空");
                prescriptionService.approve(id, pharmacistId, reason);
                break;
            case "reject":
                if (pharmacistId == null) return Result.fail("药师ID不能为空");
                if (reason == null) return Result.fail("驳回原因不能为空");
                prescriptionService.reject(id, pharmacistId, reason);
                break;
            default:
                return Result.fail("无效的操作类型，可选值：submit, approve, reject");
        }
        return Result.success();
    }
    /**
     * 发药
     * */
    @PostMapping("/{id}/dispense")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
    public Result<Void> dispense(@PathVariable Long id,
                                 @RequestParam Long pharmacistId) {
        log.info("执行发药操作，处方ID: {}, 药师ID: {}", id, pharmacistId);
        prescriptionService.dispense(id, pharmacistId);
        return new Result<>(200,"发药成功",null);
    }

    /**
     * 作废处方
     */
    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
    public Result<Void> cancel(@PathVariable Long id,
                               @RequestParam String reason) {
        log.info("作废处方，处方ID: {}, 原因: {}", id, reason);
        prescriptionService.cancel(id, reason);
        return new Result<>(200,"处方已作废",null);
    }

    /**
     * 获取待审核处方列表
     */
//    @GetMapping("/pending-review")
//    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
 //   public Result<List<Prescription>> getPendingReviewList() {
 //       log.info("获取待审核处方列表");
 //       List<Prescription> list = prescriptionService.getPendingReviewList();
 //       return Result.success(list);
 //   }

    /**
     * 获取待发药处方列表
     */
//    @GetMapping("/ready-dispense")
//    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
//    public Result<List<Prescription>> getReadyToDispenseList() {
 //       log.info("获取待发药处方列表");
 //       List<Prescription> list = prescriptionService.getReadyToDispenseList();
 //       return Result.success(list);
 //   }

//    /**
//     * 根据患者姓名查询处方
//     */
//    @GetMapping("/patient")
//    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
//    public Result<List<Prescription>> getByPatientName(@RequestParam String name) {
//        log.info("根据患者姓名查询处方，患者: {}", name);
//        List<Prescription> list = prescriptionService.getByPatientName(name);
//        return Result.success(list);
//    }
//    @GetMapping("/statistics")
//    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER') or hasRole('DOCTOR')")
//    public Result<Object> statistics(@RequestParam String type) {
//        log.info("处方统计查询，type: {}", type);
//        if ("today".equals(type)) {
//            return Result.success(prescriptionService.countTodayPrescriptions());
//        } else if ("byStatus".equals(type)) {
//            return Result.success(prescriptionService.countByStatus());
//        } else {
//            return Result.fail("不支持的统计类型，可选值：today, byStatus");
//        }
//    }
    /**
     * 统计今日处方情况
     */
//    @GetMapping("/stats/today")
//    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
//    public Result<Map<String, Object>> countTodayPrescriptions() {
//        log.info("统计今日处方情况");
//        Map<String, Object> stats = prescriptionService.countTodayPrescriptions();
//        return Result.success(stats);
//    }

    /**
     * 检查处方是否可以发药
     */
//    @GetMapping("/{id}/can-dispense")
//    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
//    public Result<Boolean> canDispense(@PathVariable Long id) {
//        log.info("检查处方是否可以发药，处方ID: {}", id);
//
//        try {
//            // 获取处方
//            Prescription prescription = prescriptionService.getById(id);
//            if (prescription == null) {
//                // 如果处方不存在，返回false并在msg中说明原因
//                return new Result<>(400, "处方不存在", false);
//            }
//
//            // 简单判断：状态为2（已审核）且没有发药日期
//            boolean canDispense = prescription.getStatus() == 2 && prescription.getDispenseTime() == null;
//
//            String message = canDispense ? "可以发药" : "不可以发药（当前状态：" + prescription.getStatus() + "）";
//            return new Result<>(200, message, canDispense);
//
//        } catch (Exception e) {
//            log.error("检查处方是否可以发药失败", e);
//            return new Result<>(500, "检查失败：" + e.getMessage(), false);
//        }
//    }

//    /**
//     * 获取处方总金额
//     */
//    @GetMapping("/{id}/amount")
//    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
//    public Result<BigDecimal> getPrescriptionAmount(@PathVariable Long id) {
//        log.info("获取处方总金额，处方ID: {}", id);
//        BigDecimal amount = prescriptionService.getPrescriptionAmount(id);
//        return Result.success(amount);
//    }

    /**
     * 获取处方状态统计
     */
//    @GetMapping("/stats/by-status")
//    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
//    public Result<Map<Integer, Long>> countByStatus() {
//        log.info("获取处方状态统计");
//        Map<Integer, Long> stats = prescriptionService.countByStatus();
//        return Result.success(stats);
//    }


    /**
     * 根据医生ID查询处方（已存在，可能IDE没检测到）
     */
//    @GetMapping("/doctor/{doctorId}")
//    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
//    public Result<List<Prescription>> getByDoctorId(@PathVariable Long doctorId) {
//        log.info("根据医生ID查询处方，医生ID: {}", doctorId);
//        List<Prescription> list = prescriptionService.getByDoctorId(doctorId);
//        return Result.success(list);
//    }

    /**
     * 更新处方总金额（当处方明细变化时调用）
     */
//    @PutMapping("/{id}/update-amount")
//    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
//    public Result<BigDecimal> updateTotalAmount(@PathVariable Long id) {
//        log.info("更新处方总金额，处方ID: {}", id);
//        prescriptionService.updateTotalAmount(id);
//        BigDecimal amount = prescriptionService.getPrescriptionAmount(id);
//        return Result.success("处方总金额已更新", amount);
//    }

    /**
     * 批量更新处方状态（管理员功能）
     */
    @PostMapping("/batch/status")
    @PreAuthorize("hasRole('ADMIN') ")
    public Result<Void> batchUpdateStatus(@RequestBody BatchUpdateStatusRequest request) {
        log.info("批量更新处方状态，处方IDs: {}, 新状态: {}",
                request.getIds(), request.getStatus());
        prescriptionService.batchUpdateStatus(request.getIds(), request.getStatus());
        return new Result<>(200,"批量更新完成",null);
    }

//    /**
//     * 获取处方中的药品ID列表（用于审方模块）
//     */
//    @GetMapping("/{id}/drug-ids")
//    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
//    public Result<List<Long>> getDrugIds(@PathVariable Long id) {
//        log.info("获取处方中的药品ID列表，处方ID: {}", id);
//        List<Long> drugIds = prescriptionService.getDrugIdsByPrescription(id);
//        return Result.success(drugIds);
//    }
    @GetMapping("/query")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER') or hasRole('DOCTOR')")
    public Result<Object> query(@RequestParam String type,
                                @RequestParam(required = false) Long id,
                                @RequestParam(required = false) String patientName,
                                @RequestParam(required = false) Long doctorId) {
        log.info("处方聚合查询，type: {}", type);
        switch (type) {
            case "byPatient":
                if (patientName == null) return Result.fail("患者姓名不能为空");
                return Result.success(prescriptionService.getByPatientName(patientName));
            case "byDoctor":
                if (doctorId == null) return Result.fail("医生ID不能为空");
                return Result.success(prescriptionService.getByDoctorId(doctorId));
            case "canDispense":
                if (id == null) return Result.fail("处方ID不能为空");
                return Result.success(prescriptionService.canDispense(id));
            case "amount":
                if (id == null) return Result.fail("处方ID不能为空");
                return Result.success(prescriptionService.getPrescriptionAmount(id));
            case "drugIds":
                if (id == null) return Result.fail("处方ID不能为空");
                return Result.success(prescriptionService.getDrugIdsByPrescription(id));
            default:
                return Result.fail("不支持的查询类型，可选值：byPatient, byDoctor, canDispense, amount, drugIds");
        }
    }
    // 请求参数类
    @Data  // 添加这个注解
    public static class BatchUpdateStatusRequest {
        private List<Long> ids;
        private Integer status;
    }
    // com.pharmacy.system.controller.PrescriptionController.java
    @PostMapping("/return")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST')")
    public Result<?> returnPrescription(@RequestBody PrescriptionReturnDTO dto) {
        Long operatorId = SecurityUtil.getCurrentUserId();
        String operatorName = SecurityUtil.getCurrentUsername();
        prescriptionService.processReturn(dto, operatorId, operatorName);
        return Result.success("退药成功");
    }
}