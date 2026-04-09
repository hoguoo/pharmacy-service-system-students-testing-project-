package com.pharmacy.system.controller;


import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pharmacy.system.common.Result;
import com.pharmacy.system.common.utils.SecurityUtil;
import com.pharmacy.system.entity.dto.*;
import com.pharmacy.system.entity.PurchaseOrder;
import com.pharmacy.system.service.PurchaseOrderService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;
import java.util.List;

@RestController
@RequestMapping("/api/purchase")
@RequiredArgsConstructor
public class PurchaseOrderController {

    private final PurchaseOrderService purchaseOrderService;

    /**
     * 生成采购建议
     */
    @Operation(summary = "生成采购建议", description = "根据库存预警、销量预测等生成采购建议列表")
    @GetMapping("/suggestions")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    public Result<List<PurchaseSuggestionDTO>> generateSuggestions() {
        return Result.success(purchaseOrderService.generateSuggestions());
    }

    /**
     * 创建采购订单
     */
    @Operation(summary = "创建采购订单", description = "根据采购建议或手动输入创建订单，状态为待处理")
    @PostMapping("/order")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    public Result<PurchaseOrder> createOrder(@Valid @RequestBody PurchaseOrderCreateDTO createDTO) {
        Long operatorId = SecurityUtil.getCurrentUserId();
        String operatorName = SecurityUtil.getCurrentUsername();
        PurchaseOrder order = purchaseOrderService.createOrder(createDTO, operatorId, operatorName);
        return Result.success(order);
    }

    /**
     * 分页查询采购订单
     */
    @Operation(summary = "分页查询采购订单", description = "支持按订单号、供应商、状态、日期范围筛选")
    @GetMapping("/order/page")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER', 'PHARMACIST')")
    public Result<IPage<PurchaseOrderDTO>> pageQuery(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String orderNo,
            @RequestParam(required = false) String supplierName,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate) {
        Page<PurchaseOrder> page = new Page<>(pageNum, pageSize);
        return Result.success(purchaseOrderService.pageQuery(page, orderNo, supplierName, status, startDate, endDate));
    }

    /**
     * 查询订单详情
     */
    @Operation(summary = "查询订单详情", description = "返回订单基本信息及明细列表")
    @GetMapping("/order/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER', 'PHARMACIST')")
    public Result<PurchaseOrderDTO> getOrderDetail(@PathVariable Long id) {
        return Result.success(purchaseOrderService.getOrderDetail(id));
    }

    /**
     * 更新订单基本信息（仅待处理状态可修改）
     */
    @Operation(summary = "更新订单基本信息", description = "仅待处理状态的订单可修改，可调整供应商、预期到货日期等")
    @PutMapping("/order")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    public Result<PurchaseOrder> updateOrder(@Valid @RequestBody PurchaseOrderUpdateDTO updateDTO) {
        return Result.success(purchaseOrderService.updateOrder(updateDTO));
    }

    /**
     * 取消订单
     */
    @Operation(summary = "取消订单", description = "仅待处理状态的订单可取消，需提供取消原因")
    @PutMapping("/order/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    public Result<Void> cancelOrder(@PathVariable Long id, @RequestParam String reason) {
        Long operatorId = SecurityUtil.getCurrentUserId();
        String operatorName = SecurityUtil.getCurrentUsername();
        purchaseOrderService.cancelOrder(id, reason, operatorId, operatorName);
        return Result.success(null);
    }

    /**
     * 确认订单（待处理 -> 已确认）
     */
    @Operation(summary = "确认订单", description = "将待处理订单状态改为已确认，订单进入采购流程")
    @PutMapping("/order/{id}/approve")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    public Result<Void> approveOrder(@PathVariable Long id) {
        Long operatorId = SecurityUtil.getCurrentUserId();
        String operatorName = SecurityUtil.getCurrentUsername();
        purchaseOrderService.approveOrder(id, operatorId, operatorName);
        return Result.success(null);
    }

    /**
     * 采购收货（已确认 -> 部分收货/已完成）
     */
    @Operation(summary = "采购收货", description = "根据收货单明细更新库存，支持部分收货")
    @PostMapping("/order/receive")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    public Result<Void> receiveOrder(@Valid @RequestBody PurchaseReceiptDTO receiptDTO) {
        Long operatorId = SecurityUtil.getCurrentUserId();
        String operatorName = SecurityUtil.getCurrentUsername();
        purchaseOrderService.receiveOrder(receiptDTO, operatorId, operatorName);
        return Result.success(null);
    }
}
