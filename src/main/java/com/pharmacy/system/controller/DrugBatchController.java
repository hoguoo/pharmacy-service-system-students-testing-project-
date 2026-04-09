// src/main/java/com/pharmacy/system/controller/DrugBatchController.java
package com.pharmacy.system.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.pharmacy.system.common.Result;
import com.pharmacy.system.entity.DrugBatch;
import com.pharmacy.system.entity.dto.DrugBatchDTO;
import com.pharmacy.system.entity.query.DrugBatchQuery;
import com.pharmacy.system.entity.request.BatchCreateRequest;
import com.pharmacy.system.entity.request.BatchUpdateRequest;
import com.pharmacy.system.service.DrugBatchService;
import com.pharmacy.system.service.DrugWarningService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import java.util.*;
@Slf4j
@RestController
@RequestMapping("/drug/batch")
@Tag(name = "药品批次管理", description = "药品批次管理相关接口")
@Validated
public class DrugBatchController {

    @Resource
    private DrugWarningService drugWarningService;
    @Resource
    private DrugBatchService drugBatchService;

    @Operation(summary = "创建药品批次（同时生成追溯码）", description = "管理员或仓库管理员创建新批次，系统自动生成该批次的追溯码列表并返回")
    @PostMapping("/create")
    @PreAuthorize("hasRole('ADMIN') or hasRole('WAREHOUSE_MANAGER')")
    public Result<Map<String, Object>> createBatch(@RequestBody @Valid BatchCreateRequest request) {
        log.info("【创建药品批次】接收请求 - drugId: {}, batchNumber: {}",
                request.getDrugId(), request.getBatchNumber());

        try {
            // 1. 创建批次（仍返回 DrugBatch）
            DrugBatch batch = drugBatchService.createBatch(request);

            // 2. 生成追溯码
            List<String> traceCodes = drugBatchService.generateBatchTraceCodes(batch.getId());

            // 3. 合并返回
            Map<String, Object> result = new HashMap<>();
            result.put("batch", batch);
            result.put("traceCodes", traceCodes);

            return Result.success(result);
        } catch (Exception e) {
            log.error("【创建药品批次】异常 - 原因: {}", e.getMessage(), e);
            return Result.error("创建批次失败: " + e.getMessage());
        }
    }
//    @Operation(summary = "查询近效期批次")
//    @GetMapping("/listExpiring/{warningDays}")
//    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')")
//    public Result<List<DrugBatchDTO>> listExpiringBatches(@PathVariable int warningDays) {
//        log.info("【查询近效期批次】接收请求 - 预警天数: {}天", warningDays);
//
//        try {
//            List<DrugBatchDTO> batches = drugBatchService.listExpiringBatches(warningDays);
//            return Result.success(batches);
//        } catch (Exception e) {
//            log.error("【查询近效期批次】异常 - 原因: {}", e.getMessage(), e);
//            return Result.error("查询近效期批次失败: " + e.getMessage());
//        }
//    }
//
//    @Operation(summary = "查询已过期批次")
//    @GetMapping("/listExpired")
//    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')")
//    public Result<List<DrugBatchDTO>> listExpiredBatches() {
//        log.info("【查询已过期批次】接收请求");
//
//        try {
//            List<DrugBatchDTO> batches = drugBatchService.listExpiredBatches();
//            return Result.success(batches);
//        } catch (Exception e) {
//            log.error("【查询已过期批次】异常 - 原因: {}", e.getMessage(), e);
//            return Result.error("查询已过期批次失败: " + e.getMessage());
//        }
//    }

//    @Operation(summary = "查询库存不足批次")
//    @GetMapping("/listLowStock")
//    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')")
//    public Result<List<DrugBatchDTO>> listLowStockBatches() {
//        log.info("【查询库存不足批次】接收请求");
//
//        try {
//            List<DrugBatchDTO> batches = drugBatchService.listLowStockBatches();
//            return Result.success(batches);
//        } catch (Exception e) {
//            log.error("【查询库存不足批次】异常 - 原因: {}", e.getMessage(), e);
//            return Result.error("查询库存不足批次失败: " + e.getMessage());
//        }
//    }

    //@Operation(summary = "获取批次库存")
    //@GetMapping("/stock/{batchId}")
    //@PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')")
    //public Result<DrugBatchDTO> getBatchStock(@PathVariable Long batchId) {
    //    log.info("【获取批次库存】接收请求 - 批次ID: {}", batchId);
    //    try {
    //        DrugBatchDTO batchDTO = drugBatchService.getBatchStock(batchId);
    //        return Result.success(batchDTO);
    //    } catch (Exception e) {
    //        log.error("【获取批次库存】异常 - 批次ID: {}, 原因: {}", batchId, e.getMessage(), e);
    //        return Result.error("获取批次库存失败: " + e.getMessage());
    //    }
   // }
    @Operation(summary = "查询问题批次（近效期、已过期、库存不足）",description = "一次性返回近效期批次、已过期批次、库存不足批次，预警天数可自定义（默认30天）")
    @GetMapping("/problem")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')")
    public Result<Map<String, List<DrugBatchDTO>>> getProblemBatches(
            @RequestParam(defaultValue = "30") int warningDays) {
        log.info("【查询问题批次】接收请求 - 预警天数: {}天", warningDays);

        try {
            Map<String, List<DrugBatchDTO>> result = new HashMap<>();
            result.put("expiringBatches", drugBatchService.listExpiringBatches(warningDays));
            result.put("expiredBatches", drugBatchService.listExpiredBatches());
            result.put("lowStockBatches", drugBatchService.listLowStockBatches());
            return Result.success(result);
        } catch (Exception e) {
            log.error("【查询问题批次】异常 - 原因: {}", e.getMessage(), e);
            return Result.error("查询问题批次失败: " + e.getMessage());
        }
    }
    @Operation(summary = "批次出库（外部出库），必须处方号适用于药房发药等场景。出库后自动扣减库存并记录操作")
    @PostMapping("/outStock/{batchId}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')")
    public Result<Boolean> batchOutStock(
            @PathVariable Long batchId,
            @RequestParam Integer outQuantity,
            @RequestParam String prescriptionNo) {
        log.info("【批次出库】接收请求 - 批次ID: {}, 出库数量: {}, 处方号: {}",
                batchId, outQuantity, prescriptionNo);

        try {
            boolean success = drugBatchService.batchOutStock(batchId, outQuantity, prescriptionNo);
            return Result.success(success);
        } catch (Exception e) {
            log.error("【批次出库】异常 - 批次ID: {}, 原因: {}", batchId, e.getMessage(), e);
            return Result.error("批次出库失败: " + e.getMessage());
        }
    }

    @Operation(summary = "批次报损", description = "记录报损数量及原因，扣减库存，可用于过期、破损等场景")
    @PostMapping("/damage/{batchId}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('WAREHOUSE_MANAGER')")
    public Result<Boolean> batchDamage(
            @PathVariable Long batchId,
            @RequestParam Integer damageQuantity,
            @RequestParam String reason) {
        log.info("【批次报损】接收请求 - 批次ID: {}, 报损数量: {}, 原因: {}",
                batchId, damageQuantity, reason);

        try {
            boolean success = drugBatchService.batchDamage(batchId, damageQuantity, reason);
            return Result.success(success);
        } catch (Exception e) {
            log.error("【批次报损】异常 - 批次ID: {}, 原因: {}", batchId, e.getMessage(), e);
            return Result.error("批次报损失败: " + e.getMessage());
        }
    }

//    @Operation(summary = "生成批次追溯码")
//    @GetMapping("/generateTraceCodes/{batchId}")
//    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')")
//    public Result<List<String>> generateBatchTraceCodes(@PathVariable Long batchId) {
//        log.info("【生成追溯码】接收请求 - 批次ID: {}", batchId);
//
//        try {
//            List<String> traceCodes = drugBatchService.generateBatchTraceCodes(batchId);
//            return Result.success(traceCodes);
//        } catch (Exception e) {
//            log.error("【生成追溯码】异常 - 批次ID: {}, 原因: {}", batchId, e.getMessage(), e);
//            return Result.error("生成追溯码失败: " + e.getMessage());
//        }
//    }
    @Operation(summary = "更新批次信息")
    @PutMapping("/update/{batchId}")
    @PreAuthorize("hasRole('ADMIN') or  hasRole('WAREHOUSE_MANAGER')")
    public Result<Boolean> updateBatch(
            @PathVariable Long batchId,
            @RequestBody @Valid BatchUpdateRequest request) {
        log.info("【更新批次信息】接收请求 - 批次ID: {}", batchId);

        try {
            boolean success = drugBatchService.updateBatch(batchId, request);
            if (success) {
                return Result.success(true);
            } else {
                return Result.fail("更新批次信息失败");
            }
        } catch (Exception e) {
            log.error("【更新批次信息】异常 - 批次ID: {}, 原因: {}", batchId, e.getMessage(), e);
            return Result.error("更新批次信息失败: " + e.getMessage());
        }
    }
    @Operation(summary = "通用批次库存更新（可用于调拨、领用等内部出库）", description = "支持正数（入库）和负数（出库），出库时必须提供处方号或原因，适用于内部调拨、领用等场景")
    @PostMapping("/updateStock/{batchId}")
    @PreAuthorize("hasRole('ADMIN') or  hasRole('WAREHOUSE_MANAGER')")
    public Result<Boolean> updateBatchStock(

            @PathVariable Long batchId,
            @RequestParam Integer quantityChange, // 接收的参数是库存变动quantityChange，负数表示出库，正数表示入库
            @RequestParam(required = false) String prescriptionNo, // 选填
            @RequestParam(required = false) String reason) { // 选填，但与prescriptionNo不能同时为空
        log.info("【通用库存更新】接收请求 - 批次ID: {}, 数量变化: {}, 处方号: {}, 原因: {}",
                batchId, quantityChange, prescriptionNo, reason);

        // 关键：在Controller层增加业务校验
        if (quantityChange < 0) { // 出库操作
            boolean hasPrescriptionNo = StringUtils.isNotBlank(prescriptionNo);
            boolean hasReason = StringUtils.isNotBlank(reason);
            if (!hasPrescriptionNo && !hasReason) {
                log.warn("【通用库存更新】失败 - 出库操作必须提供处方号或原因");
                return Result.error("出库操作必须填写处方号或出库原因");
            }
        }

        try {
            boolean success = drugBatchService.updateBatchStock(batchId, quantityChange, prescriptionNo, null,reason);
            return Result.success(success);
        } catch (Exception e) {
            log.error("【通用库存更新】异常 - 批次ID: {}, 原因: {}", batchId, e.getMessage(), e);
            return Result.error("更新库存失败: " + e.getMessage());
        }
    }

    @Operation(summary = "删除批次")
    @DeleteMapping("/delete/{batchId}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('WAREHOUSE_MANAGER')")
    public Result<Boolean> deleteBatch(@PathVariable Long batchId) {
        log.info("【删除批次】接收请求 - 批次ID: {}", batchId);

        try {
            boolean success = drugBatchService.deleteBatch(batchId);
            if (success) {
                return Result.success(true);
            } else {
                return Result.fail("删除批次失败");
            }
        } catch (Exception e) {
            log.error("【删除批次】异常 - 批次ID: {}, 原因: {}", batchId, e.getMessage(), e);
            return Result.error("删除批次失败: " + e.getMessage());
        }
    }

    @Operation(summary = "根据ID查询批次")
    @GetMapping("/get/{batchId}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')")
    public Result<DrugBatchDTO> getBatchById(@PathVariable Long batchId) {
        log.info("【查询批次详情】接收请求 - 批次ID: {}", batchId);

        try {
            DrugBatchDTO batch = drugBatchService.getBatchById(batchId);
            return Result.success(batch);
        } catch (Exception e) {
            log.error("【查询批次详情】异常 - 批次ID: {}, 原因: {}", batchId, e.getMessage(), e);
            return Result.error("查询批次详情失败: " + e.getMessage());
        }
    }

    @Operation(summary = "分页查询批次列表")
    @GetMapping("/page")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')")
    public Result<IPage<DrugBatchDTO>> pageQuery(@Valid DrugBatchQuery query) {
        log.info("【分页查询批次列表】接收请求 - 参数: {}", query);

        try {
            IPage<DrugBatchDTO> page = drugBatchService.pageQuery(query);
            return Result.success(page);
        } catch (Exception e) {
            log.error("【分页查询批次列表】异常 - 原因: {}", e.getMessage(), e);
            return Result.error("查询批次列表失败: " + e.getMessage());
        }
    }

//    @Operation(summary = "查询药品的所有批次")
//    @GetMapping("/listByDrug/{drugId}")
//    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')")
//    public Result<List<DrugBatchDTO>> listByDrugId(@PathVariable Long drugId) {
//        log.info("【查询药品批次列表】接收请求 - 药品ID: {}", drugId);
//
//        try {
//            List<DrugBatchDTO> batches = drugBatchService.listByDrugId(drugId);
//            return Result.success(batches);
//        } catch (Exception e) {
//            log.error("【查询药品批次列表】异常 - 药品ID: {}, 原因: {}", drugId, e.getMessage(), e);
//            return Result.error("查询药品批次列表失败: " + e.getMessage());
//        }
//    }
    @Operation(summary = "以批次数据为主刷新药品库存并生成预警")
    @PostMapping("/refresh/stock")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')")
    public Result<Boolean> refreshStockFromBatch(
            @RequestParam(required = false) Long drugId) {
        log.info("【刷新药品库存】接收请求 - 药品ID: {}", drugId);

        try {
            drugBatchService.refreshStockAndCreateWarning(drugId);
            return Result.success("库存刷新完成，已生成相关预警",true);
        } catch (Exception e) {
            log.error("【刷新药品库存】异常", e);
            return Result.error("刷新失败: " + e.getMessage());
        }
    }
    @Operation(summary = "根据追溯码查询批次追溯信息")
    @GetMapping("/trace/{traceCode}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')")
    public Result<Map<String, Object>> getBatchTraceInfoByTraceCode(
            @PathVariable String traceCode) {
        log.info("【查询批次追溯信息】接收请求 - 追溯码: {}", traceCode);

        try {
            // 参数校验
            if (StringUtils.isBlank(traceCode)) {
                return Result.error("追溯码不能为空");
            }

            // 调用Service层方法
            Map<String, Object> traceInfo = drugBatchService.getBatchTraceInfoByTraceCode(traceCode);

            return Result.success("查询成功", traceInfo);

        } catch (Exception e) {
            log.error("【查询批次追溯信息】异常 - 追溯码: {}, 原因: {}", traceCode, e.getMessage(), e);
            return Result.error("查询批次追溯信息失败: " + e.getMessage());
        }
    }
//    @Operation(summary = "检查批次号是否存在")
//    @GetMapping("/checkBatchNumber")
//    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('WAREHOUSE_MANAGER')")
//    public Result<Map<String, Object>> checkBatchNumber(@RequestParam String batchNumber) {
//        log.info("【检查批次号】接收请求 - 批次号: {}", batchNumber);
//
//        try {
//            // 使用MyBatis-Plus的lambda查询
//            LambdaQueryWrapper<DrugBatch> wrapper = new LambdaQueryWrapper<>();
//            wrapper.eq(DrugBatch::getBatchNumber, batchNumber)
//                    .eq(DrugBatch::getIsDeleted, 0);
//
//            DrugBatch drugBatch = drugBatchService.getOne(wrapper);
//
//            if (drugBatch == null) {
//                // 返回简单结果
//                Map<String, Object> result = new HashMap<>();
//                result.put("exists", false);
//                result.put("message", "批次号不存在");
//                return Result.success(result);
//            }
//
//            // 批次存在，转换为Map返回
//            Map<String, Object> result = new HashMap<>();
//            result.put("exists", true);
//            result.put("message", "批次号存在");
//
//            // 使用反射或手动设置字段
//            Map<String, Object> batchInfo = new HashMap<>();
//            batchInfo.put("id", drugBatch.getId());
//            batchInfo.put("batchNumber", drugBatch.getBatchNumber());
//            batchInfo.put("drugId", drugBatch.getDrugId());
//            batchInfo.put("manufactureDate", drugBatch.getManufactureDate());
//            batchInfo.put("expiryDate", drugBatch.getExpiryDate());
//            batchInfo.put("quantity", drugBatch.getQuantity());
//            batchInfo.put("stockQuantity", drugBatch.getStockQuantity());
//            batchInfo.put("supplier", drugBatch.getSupplier());
//            batchInfo.put("status", drugBatch.getStatus());
//            batchInfo.put("purchasePrice", drugBatch.getPurchasePrice());
//            batchInfo.put("warehouseId", drugBatch.getWarehouseId());
//            batchInfo.put("createTime", drugBatch.getCreateTime());
//            batchInfo.put("remark", drugBatch.getRemark());
//
//            result.put("batchInfo", batchInfo);
//
//            return Result.success(result);
//
//        } catch (Exception e) {
//            log.error("【检查批次号】异常 - 批次号: {}, 原因: {}", batchNumber, e.getMessage(), e);
//            return Result.error("检查批次号失败: " + e.getMessage());
//        }
//    }
}