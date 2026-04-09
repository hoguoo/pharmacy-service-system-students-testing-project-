package com.pharmacy.system.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pharmacy.system.common.BusinessException;
import com.pharmacy.system.common.Result;
import com.pharmacy.system.entity.Drug;
import com.pharmacy.system.entity.StockUpdateRequest;
import com.pharmacy.system.service.DrugService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/drug")
public class DrugController {
    private static final Logger log = LoggerFactory.getLogger(DrugController.class);

    @Resource
    private DrugService drugService;

    // 新增药品接口
    @Operation(summary = "新增药品（支持单个或批量）")
    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')")
    public Result<?> addDrug(@RequestBody Object payload) {
        log.info("【新增药品】接收请求");

        try {
            if (payload instanceof Drug) {
                Drug drug = (Drug) payload;
                log.info("单个新增 - drugCode: {}, name: {}", drug.getDrugCode(), drug.getName());
                // 基础参数校验（从原addDrug方法提取）
                if (drug.getDrugType() == null) {
                    return Result.fail("药品类型drugType不能为空（1-西药，2-中药，3-中成药）");
                }
                if (drug.getUnitPrice() == null || drug.getUnitPrice().compareTo(BigDecimal.ZERO) < 0) {
                    return Result.fail("单价unitPrice必须 ≥ 0");
                }
                if (drug.getStockQuantity() == null || drug.getStockQuantity() < 0) {
                    return Result.fail("库存stockQuantity必须 ≥ 0");
                }
                if (drug.getPrescriptionType() == null) {
                    return Result.fail("处方类型prescriptionType不能为空（1-处方药，2-非处方药）");
                }
                boolean success = drugService.addDrug(drug);
                return success ? Result.success(true) : Result.fail("新增药品失败");
            } else if (payload instanceof List<?>) {
                List<?> list = (List<?>) payload;
                if (list.isEmpty() || !(list.get(0) instanceof Drug)) {
                    return Result.fail("批量新增必须提供药品列表");
                }
                List<Drug> drugs = (List<Drug>) list;
                log.info("批量新增 - 数量: {}", drugs.size());
                boolean success = drugService.addDrugBatch(drugs);
                return success ? Result.success(true) : Result.fail("批量新增药品失败");
            }
            return Result.fail("无效的请求数据格式");
        } catch (BusinessException e) {
            log.warn("【新增药品】业务异常: {}", e.getMessage());
            return Result.fail(e.getMessage());
        } catch (Exception e) {
            log.error("【新增药品】异常", e);
            return Result.error("新增药品异常：" + e.getMessage());
        }
    }

    // 分页查询药品接口
    @Operation(summary = "分页查询药品", description = "支持按名称、药品类型、处方类型筛选，支持按名称/编码/库存排序")
    @GetMapping("/page")
    @PreAuthorize("hasAnyRole('ADMIN', 'PHARMACIST', 'DOCTOR', 'CASHIER', 'USER')")
    public Result<IPage<Drug>> pageQuery(
            @RequestParam @NotNull(message = "页码pageNum不能为空") @Min(value = 1, message = "页码pageNum不能小于1") Integer pageNum,
            @RequestParam @NotNull(message = "页大小pageSize不能为空") @Min(value = 1, message = "页大小pageSize不能小于1") Integer pageSize,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) Byte drugType,
            @RequestParam(required = false) Byte prescriptionType,
            @RequestParam(required = false, defaultValue = "createTime desc") String sort
    ) {
        log.info("【分页查询药品】接收请求 - pageNum: {}, pageSize: {}", pageNum, pageSize);

        try {
            String realName = (name == null || name.trim().isEmpty()) ? null : name.trim();
            Page<Drug> page = new Page<>(pageNum, pageSize);

            IPage<Drug> drugPage = drugService.pageQuery(page, realName, drugType, prescriptionType, sort);

            log.info("【分页查询药品】成功 - 总条数: {}", drugPage.getTotal());
            return Result.success(drugPage);
        } catch (Exception e) {
            log.error("【分页查询药品】异常 - 原因: {}", e.getMessage(), e);
            return Result.error("分页查询药品异常：" + e.getMessage());
        }
    }

    @Operation(summary = "按ID查询药品接口")
    @GetMapping("/getById")
    @PreAuthorize("hasAnyRole('ADMIN', 'PHARMACIST', 'DOCTOR', 'CASHIER', 'USER')")
    public Result<Drug> getById(
            @RequestParam @NotNull(message = "药品ID不能为空") Long id
    ) {
        log.info("【按ID查询药品】接收请求 - 药品ID: {}", id);

        try {
            Drug drug = drugService.getDrugById(id);

            if (drug != null && drug.getIsDeleted() == 0) {
                return Result.success(drug);
            } else {
                return Result.fail("药品不存在或已删除");
            }
        } catch (Exception e) {
            log.error("【按ID查询药品】异常 - 药品ID: {}, 异常信息: {}", id, e.getMessage(), e);
            return Result.error("按ID查询药品异常：" + e.getMessage());
        }
    }

    // 库存更新接口
//    @Operation(summary = "更新库存")
//    @PutMapping("/updateStock")
//    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')")
//    public Result<Boolean> updateStock(
//            @RequestParam @NotNull(message = "药品ID不能为空") Long id,
//            @RequestParam @Min(value = 0, message = "库存不能为负数") Integer stockQuantity,
//            @RequestParam(required = false) Long batchId,  // 添加这个可选参数
//            @RequestParam @NotNull(message = "仓库ID不能为空") Long warehouseId
//    ) {
//        log.info("【更新药品库存】接收请求 - 药品ID: {}, 新库存: {}, 批次ID: {}", id, stockQuantity, batchId);
//
//        try {
//            // 检查药品是否存在
//            if (!drugService.checkDrugExists(id)) {
//                return Result.fail("药品不存在或已删除，无法更新库存");
//            }
//
//            boolean updateFlag = drugService.updateStockById(id, stockQuantity, batchId,warehouseId);
//
//            if (updateFlag) {
//                log.info("【更新药品库存】成功 - 药品ID: {}, 新库存: {}", id, stockQuantity);
//                return Result.success(true);
//            } else {
//                return Result.fail("更新库存失败");
//            }
//        } catch (BusinessException e) {
//            log.warn("【更新药品库存】业务校验失败 - 药品ID: {}, 原因: {}", id, e.getMessage());
//            return Result.fail(e.getMessage());
//        } catch (Exception e) {
//            log.error("【更新药品库存】异常 - 药品ID: {}, 新库存: {}, 异常信息: {}", id, stockQuantity, e.getMessage(), e);
//            return Result.error("更新库存异常：" + e.getMessage());
//        }
//    }
//
//    @PutMapping("/updateStockBatch")
//    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')")
//    public Result<Boolean> updateStockBatch(@RequestBody @Valid List<StockUpdateRequest> stockUpdates) {
//        log.info("【批量更新药品库存】接收请求，共接收 {} 个库存更新", stockUpdates.size());
//
//        try {
//            boolean updateFlag = drugService.updateStockBatch(stockUpdates);
//            return updateFlag ? Result.success(true) : Result.fail("批量更新库存失败");
//        } catch (BusinessException e) {
//            log.warn("【批量更新药品库存】业务异常 - 原因: {}", e.getMessage());
//            return Result.fail(e.getMessage());
//        } catch (Exception e) {
//            log.error("【批量更新药品库存】异常 - 异常信息: {}", e.getMessage(), e);
//            return Result.error("批量更新库存异常：" + e.getMessage());
//        }
//    }
    @Operation(summary = "更新库存（支持单个或批量）")
    @PutMapping("/updateStock")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')")
    public Result<Boolean> updateStock(@RequestBody @Valid List<StockUpdateRequest> stockUpdates) {
        log.info("【更新药品库存】接收请求，共 {} 个库存更新", stockUpdates.size());

        try {
            // 校验列表非空
            if (stockUpdates == null || stockUpdates.isEmpty()) {
                return Result.fail("请提供至少一个库存更新");
            }

            // 直接调用批量更新方法（原 updateStockBatch 的逻辑）
            boolean updateFlag = drugService.updateStockBatch(stockUpdates);
            return updateFlag ? Result.success(true) : Result.fail("更新库存失败");
        } catch (BusinessException e) {
            log.warn("【更新药品库存】业务异常 - 原因: {}", e.getMessage());
            return Result.fail(e.getMessage());
        } catch (Exception e) {
            log.error("【更新药品库存】异常 - 异常信息: {}", e.getMessage(), e);
            return Result.error("更新库存异常：" + e.getMessage());
        }
    }
    @Operation(summary = "更新药品信息")
    @PutMapping("/update")
    @PreAuthorize("hasAnyRole('ADMIN', 'PHARMACIST', 'WAREHOUSE_MANAGER')")
    public Result<Boolean> updateDrug(@RequestBody @Valid Drug drug) {
        log.info("【更新药品】接收请求 - 药品ID: {}, 药品名称: {}", drug.getId(), drug.getName());

        try {
            boolean updateFlag = drugService.updateDrug(drug);

            if (updateFlag) {
                log.info("【更新药品】成功 - 药品ID: {}", drug.getId());
                return Result.success("药品更新成功", true);
            } else {
                return Result.fail("药品更新失败");
            }
        } catch (BusinessException e) {
            log.warn("【更新药品】业务校验失败 - 药品ID: {}, 原因: {}", drug.getId(), e.getMessage());
            return Result.fail(e.getMessage());
        } catch (Exception e) {
            log.error("【更新药品】异常 - 药品ID: {}, 异常信息: {}", drug.getId(), e.getMessage(), e);
            return Result.error("更新药品异常：" + e.getMessage());
        }
    }
    // 删除药品接口
    @Operation(summary = "删除药品（支持逻辑删除和物理删除）")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')")
    public Result<Boolean> deleteDrug(
            @PathVariable @NotNull(message = "删除ID不能为空") Long id,
            @RequestParam(defaultValue = "logical") String type,
            @RequestParam(required = false) String reason) {
        log.info("【删除药品】接收请求 - 药品ID: {}, 类型: {}, 原因: {}", id, type, reason);

        try {
            if ("logical".equalsIgnoreCase(type)) {
                boolean deleteFlag = drugService.deleteById(id);
                if (deleteFlag) {
                    log.info("【逻辑删除】成功 - 药品ID: {}", id);
                    return Result.success(true);
                } else {
                    return Result.fail("逻辑删除药品失败");
                }
            } else if ("physical".equalsIgnoreCase(type)) {
                if (reason == null || reason.trim().isEmpty()) {
                    return Result.fail("物理删除必须提供原因");
                }
                boolean deleteFlag = drugService.physicalDeleteById(id, reason);
                if (deleteFlag) {
                    log.info("【物理删除】成功 - 药品ID: {}", id);
                    return Result.success(true);
                } else {
                    return Result.fail("物理删除药品失败");
                }
            } else {
                return Result.fail("无效的删除类型，可选值：logical, physical");
            }
        } catch (BusinessException e) {
            log.warn("【删除药品】业务校验失败 - 药品ID: {}, 原因: {}", id, e.getMessage());
            return Result.fail(e.getMessage());
        } catch (Exception e) {
            log.error("【删除药品】异常 - 药品ID: {}, 异常信息: {}", id, e.getMessage(), e);
            return Result.error("删除药品异常：" + e.getMessage());
        }
    }
    @Operation(summary = "恢复逻辑删除的药品")
    @PutMapping("/restore/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST')")
    public Result<Boolean> restoreDeletedDrug(@PathVariable @NotNull(message = "药品ID不能为空") Long id) {
        log.info("【恢复逻辑删除药品】接收请求 - 药品ID: {}", id);

        try {
            boolean restoreFlag = drugService.restoreDeletedDrug(id);

            if (restoreFlag) {
                log.info("【恢复逻辑删除药品】成功 - 药品ID: {}", id);
                return Result.success("药品恢复成功", true);
            } else {
                return Result.fail("药品恢复失败");
            }
        } catch (BusinessException e) {
            log.warn("【恢复逻辑删除药品】业务校验失败 - 药品ID: {}, 原因: {}", id, e.getMessage());
            return Result.fail(e.getMessage());
        } catch (Exception e) {
            log.error("【恢复逻辑删除药品】异常 - 药品ID: {}, 异常信息: {}", id, e.getMessage(), e);
            return Result.error("恢复药品异常：" + e.getMessage());
        }
    }

}