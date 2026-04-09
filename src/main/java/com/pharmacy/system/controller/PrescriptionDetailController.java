// src/main/java/com/pharmacy/system/controller/PrescriptionDetailController.java
package com.pharmacy.system.controller;

import com.pharmacy.system.common.Result;
import com.pharmacy.system.entity.PrescriptionDetail;
import com.pharmacy.system.service.PrescriptionDetailService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import lombok.AllArgsConstructor;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@RestController
@RequestMapping("/api/prescription-detail")
@RequiredArgsConstructor
public class PrescriptionDetailController {

    private final PrescriptionDetailService prescriptionDetailService;

    /**
     * 根据药品ID查询处方明细（药品追溯）
     */
    @Operation(summary = "根据药品ID查询处方明细", description = "用于药品追溯，返回所有包含该药品的处方明细列表")
    @GetMapping("/drug/{drugId}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
    public Result<List<PrescriptionDetail>> getDetailsByDrugId(@PathVariable Long drugId) {
        log.info("根据药品ID查询处方明细，药品ID: {}", drugId);
        List<PrescriptionDetail> details = prescriptionDetailService.getDetailsByDrugId(drugId);
        return Result.success(details);
    }

    /**
     * 统计药品某日总用量
     */
    @Operation(summary = "统计药品单日总用量", description = "统计指定药品在某日的总用量（数量之和），date为空则默认当天")
    @GetMapping("/statistics/quantity")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
    public Result<BigDecimal> getTotalQuantityByDrugAndDate(
            @RequestParam Long drugId,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate date) {

        log.info("统计药品用量，药品ID: {}, 日期: {}", drugId, date);
        BigDecimal total = prescriptionDetailService.getTotalQuantityByDrugAndDate(drugId, date);
        return Result.success(total);
    }

    /**
     * 批量统计药品用量（多药品多日期）
     */
    @Operation(summary = "批量统计药品用量", description = "支持多个药品、多日期批量统计，返回每个药品每日总用量")
    @PostMapping("/statistics/batch")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
    public Result<List<DrugQuantityStat>> batchGetTotalQuantity(
            @RequestBody List<DrugDateRequest> requests) {

        log.info("批量统计药品用量，请求数量: {}", requests.size());
        List<DrugQuantityStat> stats = requests.stream().map(request -> {
            BigDecimal total = prescriptionDetailService.getTotalQuantityByDrugAndDate(
                    request.getDrugId(), request.getDate());
            return new DrugQuantityStat(request.getDrugId(), request.getDate(), total);
        }).collect(Collectors.toList());

        return Result.success(stats);
    }

    // 请求和响应DTO
    @Data  // 添加这个注解
    public static class DrugDateRequest {
        private Long drugId;
        private LocalDate date;
    }

    @Data
    @AllArgsConstructor
    public static class DrugQuantityStat {
        private Long drugId;
        private LocalDate date;
        private BigDecimal totalQuantity;
    }
}