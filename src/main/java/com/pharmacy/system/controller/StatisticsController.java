package com.pharmacy.system.controller;


import com.pharmacy.system.common.Result;
import com.pharmacy.system.service.DrugService;
import com.pharmacy.system.service.DrugBatchService;
import com.pharmacy.system.service.DrugWarningService;
import com.pharmacy.system.service.PrescriptionService;
import com.pharmacy.system.service.PurchaseOrderService;
import com.pharmacy.system.service.WarehouseService;
import com.pharmacy.system.service.WarehouseService;
import com.pharmacy.system.entity.vo.DashboardVO;
import com.pharmacy.system.entity.vo.WarningTypeCountVO;
import com.pharmacy.system.entity.vo.DailyPrescriptionCountVO;
import com.pharmacy.system.entity.vo.DailyPurchaseOrderCountVO;
import com.pharmacy.system.entity.vo.WarehouseCapacityVO;
import com.pharmacy.system.entity.vo.DrugStockLowVO;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 数据统计与仪表盘接口
 */
@RestController
@RequestMapping("/api/statistics")
public class StatisticsController {

    @Autowired
    private DrugService drugService;

    @Autowired
    private DrugBatchService drugBatchService;

    @Autowired
    private DrugWarningService drugWarningService;

    @Autowired
    private PrescriptionService prescriptionService;

    @Autowired
    private PurchaseOrderService purchaseOrderService;

    @Autowired
    private WarehouseService warehouseService;  // 改为 WarehouseService
    @Operation(summary = "获取仪表盘数据", description = "返回首页展示的各类统计数据：药品总数、批次总数、预警统计、处方趋势、采购趋势、仓库容量、低库存药品等")
    @GetMapping("/dashboard")
    public Result<DashboardVO> getDashboardData() {
        DashboardVO vo = new DashboardVO();

        // 卡片数据
        vo.setTotalDrugs(drugService.count());
        vo.setTotalBatches(drugBatchService.count());
        vo.setTotalWarnings(drugWarningService.countAll());
        vo.setUnprocessedWarnings(drugWarningService.countUnprocessed());
        vo.setTodayPrescriptions(prescriptionService.countToday());
        vo.setTodayPurchaseOrders(purchaseOrderService.countToday());
        vo.setTotalStockValue(drugService.calculateTotalStockValue());
        vo.setAvgWarehouseUsageRate(warehouseService.calculateAvgUsageRate());

        // 预警分类统计（仅未处理）
        vo.setWarningTypeStats(drugWarningService.countByType(true));

        // 处方趋势（近7天，所有状态）
        vo.setPrescriptionTrend(prescriptionService.getDailyPrescriptionCount(7, null));

        // 采购订单趋势（近7天）
        vo.setPurchaseOrderTrend(purchaseOrderService.getDailyPurchaseOrderCount(7));

        // 仓库容量列表
        vo.setWarehouseCapacityList(warehouseService.getWarehouseCapacityList());

        // 低库存药品列表（TOP10）—— 调用 WarehouseService 中的新方法
        vo.setLowStockDrugs(warehouseService.getLowStockDrugs(10));

        // 采购订单状态分布
        vo.setPurchaseOrderStatusStats(purchaseOrderService.countByStatus());

        return Result.success(vo);
    }
}