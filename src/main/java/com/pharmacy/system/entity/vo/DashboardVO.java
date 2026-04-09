package com.pharmacy.system.entity.vo;


import lombok.Data;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 仪表盘聚合数据VO
 */
@Data
public class DashboardVO {
    // ========== 卡片数据 ==========
    /**
     * 药品总数
     */
    private Long totalDrugs;

    /**
     * 批次总数
     */
    private Long totalBatches;

    /**
     * 预警总数（包括已处理）
     */
    private Long totalWarnings;

    /**
     * 未处理预警数
     */
    private Long unprocessedWarnings;

    /**
     * 今日处方数
     */
    private Long todayPrescriptions;

    /**
     * 今日采购订单数
     */
    private Long todayPurchaseOrders;

    /**
     * 库存总价值
     */
    private BigDecimal totalStockValue;

    /**
     * 仓库平均使用率
     */
    private Double avgWarehouseUsageRate;

    // ========== 预警分类统计 ==========
    private List<WarningTypeCountVO> warningTypeStats;

    // ========== 处方趋势（近7天） ==========
    private List<DailyPrescriptionCountVO> prescriptionTrend;

    // ========== 采购订单趋势（近7天） ==========
    private List<DailyPurchaseOrderCountVO> purchaseOrderTrend;

    // ========== 仓库容量列表 ==========
    private List<WarehouseCapacityVO> warehouseCapacityList;

    // ========== 低库存药品列表（TOP10） ==========
    private List<DrugStockLowVO> lowStockDrugs;

    // ========== 采购订单状态分布 ==========
    private Map<Integer, Long> purchaseOrderStatusStats;
}