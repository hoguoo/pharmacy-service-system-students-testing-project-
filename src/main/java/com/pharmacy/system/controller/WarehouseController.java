package com.pharmacy.system.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pharmacy.system.common.Result;
import com.pharmacy.system.entity.Warehouse;
import com.pharmacy.system.entity.dto.WarehouseStockUpdateRequest;
import com.pharmacy.system.entity.dto.WarehouseTransferRequest;
import com.pharmacy.system.entity.query.*;
import com.pharmacy.system.entity.request.WarehouseTransferUpdateRequest;
import com.pharmacy.system.entity.vo.TransferSuggestionVO;
import com.pharmacy.system.entity.vo.WarehouseDrugStockVO;
import com.pharmacy.system.entity.vo.WarehouseTransferVO;
import com.pharmacy.system.service.WarehouseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.hibernate.validator.HibernateValidator;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Validated
@RestController
@RequestMapping("/warehouse")
@RequiredArgsConstructor
@Tag(name = "仓库管理", description = "仓库管理相关接口")
public class WarehouseController {

    private final WarehouseService warehouseService;

    // ==================== 仓库管理接口 ====================

    @Operation(summary = "分页查询仓库列表")
    @GetMapping("/page")
    public Result<IPage<Warehouse>> getWarehousePage(@Valid WarehouseQuery query) {
        return Result.success(warehouseService.getWarehousePage(query));
    }

    @Operation(summary = "根据ID查询仓库")
    @GetMapping("/{id}")
    public Result<Warehouse> getWarehouseById(
            @Parameter(description = "仓库ID") @PathVariable Long id) {
        Warehouse warehouse = warehouseService.getById(id);
        if (warehouse == null || warehouse.getIsDeleted() == 1) {
            return Result.fail(404, "仓库不存在");
        }
        return Result.success(warehouse);
    }

    @Operation(summary = "根据编码查询仓库")
    @GetMapping("/code/{warehouseCode}")
    public Result<Warehouse> getWarehouseByCode(
            @Parameter(description = "仓库编码") @PathVariable String warehouseCode) {
        Warehouse warehouse = warehouseService.getWarehouseByCode(warehouseCode);
        if (warehouse == null || warehouse.getIsDeleted() == 1) {
            return Result.fail(404, "仓库不存在");
        }
        return Result.success(warehouse);
    }

    @Operation(summary = "新增仓库")
    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or  hasRole('WAREHOUSE_MANAGER')")
    public Result<Boolean> saveWarehouse(@Valid @RequestBody Warehouse warehouse) {
        return Result.success(warehouseService.saveWarehouse(warehouse));
    }

    @Operation(summary = "更新仓库")
    @PutMapping
    @PreAuthorize("hasRole('ADMIN') or  hasRole('WAREHOUSE_MANAGER')")
    public Result<Boolean> updateWarehouse(@Valid @RequestBody Warehouse warehouse) {
        return Result.success(warehouseService.updateWarehouse(warehouse));
    }

    @Operation(summary = "删除仓库（逻辑删除）")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or  hasRole('WAREHOUSE_MANAGER')")
    public Result<Boolean> deleteWarehouse(
            @Parameter(description = "仓库ID") @PathVariable Long id) {
        return Result.success(warehouseService.deleteWarehouse(id));
    }

//    @Operation(summary = "检查仓库编码是否存在")
//    @GetMapping("/checkCode")
//    public Result<Boolean> checkWarehouseCodeExists(
//            @Parameter(description = "仓库编码") @RequestParam String warehouseCode,
//            @Parameter(description = "排除的仓库ID") @RequestParam(required = false) Long excludeId) {
//        return Result.success(warehouseService.checkWarehouseCodeExists(warehouseCode, excludeId));
//    }

    @Operation(summary = "查询可用仓库列表")
    @GetMapping("/available")
    public Result<List<Warehouse>> getAvailableWarehouses() {
        // 状态正常且容量未满的仓库
        List<Warehouse> warehouses = warehouseService.list()
                .stream()
                .filter(w -> w.getStatus() == 1 && w.getIsDeleted() == 0)
                .filter(w -> w.getAvailableCapacity() != null && w.getAvailableCapacity() > 0)
                .toList();
        return Result.success(warehouses);
    }

    // ==================== 仓库库存管理接口 ====================

    @Operation(summary = "分页查询仓库药品库存")
    @GetMapping("/stock/page")
    public Result<IPage<WarehouseDrugStockVO>> getWarehouseStockPage(@Valid WarehouseStockQuery query) {
        return Result.success(warehouseService.getWarehouseStockPage(query));
    }

//    @Operation(summary = "查询仓库药品库存详情")
//    @GetMapping("/stock/detail")
//    public Result<WarehouseDrugStockVO> getWarehouseStockDetail(
//            @Parameter(description = "仓库ID") @RequestParam @NotNull Long warehouseId,
//            @Parameter(description = "药品ID") @RequestParam @NotNull Long drugId) {
//        return Result.success(warehouseService.getWarehouseStock(warehouseId, drugId));
//    }

    @Operation(summary = "仓库库存聚合查询")
    @GetMapping("/stock/aggregate")
    public Result<Map<String, Object>> getStockAggregate(@Valid WarehouseStockQuery query) {
        Map<String, Object> result = new HashMap<>();
        String type = query.getType();
        if (type == null) type = "page";

        switch (type) {
            case "page":
                // 复用分页方法
                result.put("page", warehouseService.getWarehouseStockPage(query));
                break;
            case "detail":
                // 复用详情方法
                result.put("detail", warehouseService.getWarehouseStock(query.getWarehouseId(), query.getDrugId()));
                break;
            case "summary":
                // 复用汇总方法
                result.put("summary", warehouseService.getWarehouseStockSummary(query.getWarehouseId()));
                break;
            case "value":
                // 复用价值计算方法
                result.put("value", warehouseService.calculateWarehouseStockValue(query.getWarehouseId()));
                break;
            case "capacity":
                // 复用容量查询方法
                if (query.getWarehouseId() != null) {
                    result.put("capacities", warehouseService.getWarehouseCapacity(query.getWarehouseId()));
                } else {
                    result.put("capacities", warehouseService.getAllWarehouseCapacity());
                }
                break;
            case "distribution":
                // 复用分布查询方法
                result.put("distribution", warehouseService.getDrugStockDistribution(query.getDrugId()));
                break;
            case "full":
                // 一次返回多项（根据需要调整）
                result.put("summary", warehouseService.getWarehouseStockSummary(null));
                result.put("capacities", warehouseService.getAllWarehouseCapacity());
                result.put("page", warehouseService.getWarehouseStockPage(query));
                break;
            default:
                return Result.fail("不支持的 type 参数");
        }
        return Result.success(result);
    }



//    @Operation(summary = "查询低于安全库存的药品")
//    @GetMapping("/stock/belowSafety")
//    public Result<List<WarehouseDrugStockVO>> getBelowSafetyStock(
//            @Parameter(description = "仓库ID") @RequestParam(required = false) Long warehouseId) {
//        if (warehouseId == null) {
//            return Result.fail(400, "仓库ID不能为空");
//        }
//        return Result.success(warehouseService.getBelowSafetyStock(warehouseId));
//    }
//
//    @Operation(summary = "查询高于最大库存的药品")
//    @GetMapping("/stock/aboveMax")
//    public Result<List<WarehouseDrugStockVO>> getAboveMaxStock(
//            @Parameter(description = "仓库ID") @RequestParam(required = false) Long warehouseId) {
//        if (warehouseId == null) {
//            return Result.fail(400, "仓库ID不能为空");
//        }
//        return Result.success(warehouseService.getAboveMaxStock(warehouseId));
//    }
    @Operation(summary = "查询高于最大库存的药品与低于安全库存的药品")
    @GetMapping("/stock/warnings")
    public Result<Map<String, List<WarehouseDrugStockVO>>> getStockWarnings(@RequestParam Long warehouseId) {
        Map<String, List<WarehouseDrugStockVO>> result = new HashMap<>();
        result.put("belowSafety", warehouseService.getBelowSafetyStock(warehouseId));
        result.put("aboveMax", warehouseService.getAboveMaxStock(warehouseId));
        return Result.success(result);
    }
//    @Operation(summary = "查询仓库库存汇总")
//    @GetMapping("/stock/summary/{warehouseId}")
//    public Result<Map<String, Object>> getWarehouseStockSummary(
//            @Parameter(description = "仓库ID") @PathVariable Long warehouseId) {
//        return Result.success(warehouseService.getWarehouseStockSummary(warehouseId));
//    }
//
//    @Operation(summary = "计算仓库库存价值")
//    @GetMapping("/stock/value/{warehouseId}")
//    public Result<BigDecimal> calculateWarehouseStockValue(
//            @Parameter(description = "仓库ID") @PathVariable Long warehouseId) {
//        return Result.success(warehouseService.calculateWarehouseStockValue(warehouseId));
//    }

    // ==================== 仓库调配管理接口 ====================

    @Operation(summary = "分页查询仓库调配记录")
    @GetMapping("/transfer/page")
    public Result<IPage<WarehouseTransferVO>> getTransferPage(@Valid WarehouseTransferQuery query) {
        return Result.success(warehouseService.getTransferPage(query));
    }

    @Operation(summary = "创建仓库调配单")
    @PostMapping("/transfer")
    @PreAuthorize("hasRole('ADMIN') or  hasRole('WAREHOUSE_MANAGER')")
    public Result<WarehouseTransferVO> createTransfer(@Valid @RequestBody WarehouseTransferRequest request) {
        return Result.success(warehouseService.createTransfer(request));
    }

    @Operation(summary = "确认调配单")
    @PreAuthorize("hasRole('ADMIN') or  hasRole('WAREHOUSE_MANAGER')")
    @PutMapping("/transfer/execute/{transferId}")
    public Result<Boolean> executeTransfer(
            @Parameter(description = "调配单ID") @PathVariable Long transferId) {
        return Result.success(warehouseService.executeTransfer(transferId));
    }

    @Operation(summary = "完成调配单")
    @PreAuthorize("hasRole('ADMIN') or  hasRole('WAREHOUSE_MANAGER')")
    @PutMapping("/transfer/complete/{transferId}")
    public Result<Boolean> completeTransfer(
            @Parameter(description = "调配单ID") @PathVariable Long transferId) {
        return Result.success(warehouseService.completeTransfer(transferId));
    }
    @Operation(summary = "查询调配单详情")
    @GetMapping("/transfer/{transferId}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('WAREHOUSE_MANAGER')")
    public Result<WarehouseTransferVO> getTransferDetail(@PathVariable Long transferId) {
        WarehouseTransferVO vo = warehouseService.getTransferDetail(transferId);
        return Result.success(vo);
    }
    @Operation(summary = "编辑调配单（仅允许待执行状态）")
    @PreAuthorize("hasRole('ADMIN') or hasRole('WAREHOUSE_MANAGER')")
    @PutMapping("/transfer/{transferId}")
    public Result<Boolean> updateTransfer(
            @PathVariable Long transferId,
            @Valid @RequestBody WarehouseTransferUpdateRequest request) {
        return Result.success(warehouseService.updateTransfer(transferId, request));
    }
    @Operation(summary = "取消调配单")
    @PreAuthorize("hasRole('ADMIN') or  hasRole('WAREHOUSE_MANAGER')")
    @PutMapping("/transfer/cancel/{transferId}")
    public Result<Boolean> cancelTransfer(
            @Parameter(description = "调配单ID") @PathVariable Long transferId,
            @Parameter(description = "取消原因") @RequestParam String reason) {
        return Result.success(warehouseService.cancelTransfer(transferId, reason));
    }

//    @Operation(summary = "查询待执行的调配单")
//    @GetMapping("/transfer/pending")
//    public Result<List<WarehouseTransferVO>> getPendingTransfers() {
//        return Result.success(warehouseService.getPendingTransfers());
//    }

//    @Operation(summary = "根据调配单号查询")
//    @GetMapping("/transfer/byNo/{transferNo}")
//    public Result<WarehouseTransferVO> getTransferByNo(
//            @Parameter(description = "调配单号") @PathVariable String transferNo) {
//        WarehouseTransferVO vo = warehouseService.getTransferByNo(transferNo);
//        return Result.success(vo);
//    }

    // ==================== 仓库容量监控接口 ====================

//    @Operation(summary = "查询仓库容量信息")
//    @GetMapping("/capacity/{warehouseId}")
//    public Result<Map<String, Object>> getWarehouseCapacity(
//            @Parameter(description = "仓库ID") @PathVariable Long warehouseId) {
//        return Result.success(warehouseService.getWarehouseCapacity(warehouseId));
//    }
//
//    @Operation(summary = "查询所有仓库容量信息")
//    @GetMapping("/capacity/all")
//    public Result<List<Map<String, Object>>> getAllWarehouseCapacity() {
//        return Result.success(warehouseService.getAllWarehouseCapacity());
//    }
//    @GetMapping("/capacity")
//    public Result<?> getWarehouseCapacity(@RequestParam(required = false) Long warehouseId) {
//        if (warehouseId != null) {
//            return Result.success(warehouseService.getWarehouseCapacity(warehouseId));
//        } else {
//            return Result.success(warehouseService.getAllWarehouseCapacity());
//        }
//    }
    @Operation(summary = "根据批次数据刷新仓库库存", description = "使用批次表中的数据刷新仓库药品库存表")
    @PostMapping("/refresh-stock")
    @PreAuthorize("hasRole('ADMIN') or  hasRole('WAREHOUSE_MANAGER')")
    public Result<Void> refreshWarehouseStock(
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) Long drugId) {
        log.info("【刷新仓库库存】开始，仓库ID: {}, 药品ID: {}", warehouseId, drugId);

        warehouseService.refreshWarehouseStockFromBatches(warehouseId, drugId);

        log.info("【刷新仓库库存】完成，仓库ID: {}, 药品ID: {}", warehouseId, drugId);
        return Result.success();
    }

    @Operation(summary = "分析库存差异", description = "分析仓库库存与批次库存的差异")
    @GetMapping("/analyze-differences")
    @PreAuthorize("hasRole('ADMIN') or  hasRole('WAREHOUSE_MANAGER')")
    public Result<List<Map<String, Object>>> analyzeStockDifferences() {
        log.info("【分析库存差异】开始");

        List<Map<String, Object>> differences = warehouseService.analyzeStockDifferences();

        log.info("【分析库存差异】完成，共发现 {} 个差异", differences.size());
        return Result.success(differences);
    }
//    @Operation(summary = "检查仓库容量是否足够")
//    @GetMapping("/capacity/check")
//    public Result<Boolean> checkCapacity(
//            @Parameter(description = "仓库ID") @RequestParam @NotNull Long warehouseId,
//            @Parameter(description = "所需容量") @RequestParam @NotNull Integer requiredCapacity) {
//        return Result.success(warehouseService.checkCapacity(warehouseId, requiredCapacity));
//    }

    // ==================== 库存分布查询接口 ====================

//    @Operation(summary = "查询药品在各仓库的库存分布")
//    @GetMapping("/distribution/{drugId}")
//    public Result<List<Map<String, Object>>> getDrugStockDistribution(
//            @Parameter(description = "药品ID") @PathVariable Long drugId) {
//        return Result.success(warehouseService.getDrugStockDistribution(drugId));
//    }

    // ==================== 与其他模块交互接口 ====================



//    @Operation(summary = "根据批次变化调整仓库库存")
//    @PostMapping("/adjustStock")
//    public Result<Boolean> adjustStockFromBatchChange(
//            @Parameter(description = "仓库ID") @RequestParam Long warehouseId,
//            @Parameter(description = "药品ID") @RequestParam Long drugId,
//            @Parameter(description = "批次ID") @RequestParam(required = false) Long batchId,
//            @Parameter(description = "数量变化") @RequestParam Integer quantityChange) {
//        return Result.success(warehouseService.adjustStockFromBatchChange(warehouseId, drugId, batchId, quantityChange));
//    }
    @GetMapping("/transfer/suggestions")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    public Result<List<TransferSuggestionVO>> getTransferSuggestions() {
        return Result.success(warehouseService.getTransferSuggestions());
    }
}