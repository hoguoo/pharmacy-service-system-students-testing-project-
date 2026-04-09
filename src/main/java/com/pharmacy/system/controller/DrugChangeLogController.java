package com.pharmacy.system.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pharmacy.system.common.Result;
import com.pharmacy.system.entity.DrugChangeLog;
import com.pharmacy.system.entity.dto.DrugChangeLogDTO;
import com.pharmacy.system.service.DrugChangeLogService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/drug/change-log")
public class DrugChangeLogController {

    @Resource
    private DrugChangeLogService drugChangeLogService;

    @Operation(summary = "分页查询药品变动记录")
    @GetMapping("/page")
    @PreAuthorize("hasAnyRole('ADMIN', 'PHARMACIST', 'WAREHOUSE_MANAGER')")
    public Result<IPage<DrugChangeLogDTO>> pageQuery(
            @RequestParam @NotNull(message = "页码pageNum不能为空") @Min(value = 1, message = "页码pageNum不能小于1") Integer pageNum,
            @RequestParam @NotNull(message = "页大小pageSize不能为空") @Min(value = 1, message = "页大小pageSize不能小于1") Integer pageSize,
            @RequestParam(required = false) String drugName,
            @RequestParam(required = false) Byte changeType,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime startTime,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime endTime) {

        try {
            IPage<DrugChangeLogDTO> page = drugChangeLogService.pageQuery(
                    pageNum, pageSize, drugName, changeType, startTime, endTime);
            return Result.success(page);
        } catch (Exception e) {
            return Result.error("查询药品变动记录异常: " + e.getMessage());
        }
    }

    @Operation(summary = "根据ID获取变动详情")
    @GetMapping("/detail/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PHARMACIST', 'WAREHOUSE_MANAGER')")
    public Result<DrugChangeLog> getDetail(@PathVariable @NotNull Long id) {
        try {
            DrugChangeLog changeLog = drugChangeLogService.getChangeDetail(id);
            if (changeLog != null) {
                return Result.success(changeLog);
            }
            return Result.fail("变动记录不存在");
        } catch (Exception e) {
            return Result.error("查询变动详情异常: " + e.getMessage());
        }
    }
}