package com.pharmacy.system.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pharmacy.system.common.Result;
import com.pharmacy.system.entity.dto.DrugWarningDTO;
import com.pharmacy.system.entity.query.DrugWarningQuery;
import com.pharmacy.system.service.DrugWarningService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/drug/warning")
@Tag(name = "药品预警管理", description = "药品预警管理相关接口")
@Validated
public class DrugWarningController {

    @Resource
    private DrugWarningService drugWarningService;

    @Operation(summary = "分页查询预警列表")
    @GetMapping("/page")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
    public Result<IPage<DrugWarningDTO>> pageQuery(@Valid DrugWarningQuery query) {
        log.info("【分页查询预警列表】接收请求 - 参数: {}", query);

        try {
            IPage<DrugWarningDTO> page = drugWarningService.pageQuery(query);
            return Result.success(page);
        } catch (Exception e) {
            log.error("【分页查询预警列表】异常 - 原因: {}", e.getMessage(), e);
            return Result.error("查询预警列表失败: " + e.getMessage());
        }
    }

    @Operation(summary = "处理预警")
    @PutMapping("/process/{warningId}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
    public Result<Boolean> processWarning(@PathVariable Long warningId) {
        log.info("【处理预警】接收请求 - 预警ID: {}", warningId);

        try {
            boolean success = drugWarningService.processWarning(warningId);
            if (success) {
                return Result.success("预警处理成功", true);
            } else {
                return Result.fail("预警处理失败，可能已被处理或不存在");
            }
        } catch (Exception e) {
            log.error("【处理预警】异常 - 预警ID: {}, 原因: {}", warningId, e.getMessage(), e);
            return Result.error("处理预警失败: " + e.getMessage());
        }
    }

    @Operation(summary = "预警统计")
    @GetMapping("/statistics")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
    public Result<Map<String, Object>> getWarningStatistics(
            @RequestParam(required = false) Long drugId,
            @RequestParam(required = false) Integer warningType,
            @RequestParam(required = false, defaultValue = "false") Boolean onlyUnprocessed) {

        log.info("【预警统计】接收请求 - 药品ID: {}, 预警类型: {}, 仅未处理: {}",
                drugId, warningType, onlyUnprocessed);

        try {
            Map<String, Object> statistics = drugWarningService.getWarningStatistics(drugId, warningType, onlyUnprocessed);
            return Result.success(statistics);
        } catch (Exception e) {
            log.error("【预警统计】异常 - 原因: {}", e.getMessage(), e);
            return Result.error("获取预警统计失败: " + e.getMessage());
        }
    }
    @Operation(summary = "手动触发预警检查")
    @PostMapping("/check")
    public Result<Boolean> checkWarnings(
            @RequestParam String type,      // 可选值: all, batch, consistency, refresh, recheck
            @RequestParam(required = false) Long drugId) {
        log.info("【手动触发预警检查】类型: {}, 药品ID: {}", type, drugId);

        try {
            switch (type.toLowerCase()) {
                case "all":
                    drugWarningService.checkAllDrugsWarning();
                    break;
                case "batch":
                    drugWarningService.checkAllBatchesExpiryWarning();
                    break;
                case "consistency":
                    drugWarningService.checkAndCreateConsistencyWarning(drugId);
                    break;
                case "refresh":
                    drugWarningService.refreshAllWarningsAndCreate();
                    break;
                case "recheck":
                    drugWarningService.recheckWarnings(drugId);
                    break;
                default:
                    return Result.fail("无效的检查类型");
            }
            return Result.success("预警检查已触发", true);
        } catch (Exception e) {
            log.error("【手动触发预警检查】异常", e);
            return Result.error("触发失败: " + e.getMessage());
        }
    }

 //   @Operation(summary = "获取药品的预警列表")
  //  @GetMapping("/listByDrug/{drugId}")
  //  @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')or hasRole('DOCTOR')")
  //  public Result<IPage<DrugWarningDTO>> getDrugWarnings(
  //          @PathVariable Long drugId,
  //          @RequestParam(required = false, defaultValue = "false") Boolean onlyUnprocessed,
  //          @RequestParam(required = false, defaultValue = "1") Integer pageNum,
  //
    //     log.info("【查询药品预警】接收请求 - 药品ID: {}, 仅未处理: {}", drugId, onlyUnprocessed);

  //      try {
   //         IPage<DrugWarningDTO> warnings = drugWarningService.getDrugWarnings(drugId, onlyUnprocessed, pageNum, pageSize);
   //         return Result.success(warnings);
   //     } catch (Exception e) {
    //        log.error("【查询药品预警】异常 - 药品ID: {}, 原因: {}", drugId, e.getMessage(), e);
    //        return Result.error("查询药品预警失败: " + e.getMessage());
    //    }
   // }
}
