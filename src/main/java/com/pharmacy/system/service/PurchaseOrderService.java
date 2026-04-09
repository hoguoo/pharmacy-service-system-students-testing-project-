package com.pharmacy.system.service;



import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pharmacy.system.entity.dto.*;
import com.pharmacy.system.entity.PurchaseOrder;
import com.pharmacy.system.entity.vo.DailyPurchaseOrderCountVO;

import java.util.List;
import java.util.Map;

public interface PurchaseOrderService {

    /**
     * 生成采购建议（基于安全库存预警）
     */
    List<PurchaseSuggestionDTO> generateSuggestions();

    /**
     * 创建采购订单
     */
    PurchaseOrder createOrder(PurchaseOrderCreateDTO createDTO, Long operatorId, String operatorName);

    /**
     * 更新采购订单基本信息
     */
    PurchaseOrder updateOrder(PurchaseOrderUpdateDTO updateDTO);

    /**
     * 分页查询采购订单
     */
    IPage<PurchaseOrderDTO> pageQuery(Page<PurchaseOrder> page, String orderNo, String supplierName,
                                      Integer status, String startDate, String endDate);

    /**
     * 根据ID查询订单详情（包含明细）
     */
    PurchaseOrderDTO getOrderDetail(Long orderId);

    /**
     * 取消采购订单
     */
    void cancelOrder(Long orderId, String reason, Long operatorId, String operatorName);

    /**
     * 确认采购订单（状态从待处理改为已确认）
     */
    void approveOrder(Long orderId, Long operatorId, String operatorName);

    /**
     * 采购收货（支持部分收货）
     * 收货后会创建药品批次，更新库存，并自动更新订单状态
     */
    void receiveOrder(PurchaseReceiptDTO receiptDTO, Long operatorId, String operatorName);
    /**
     * 统计今日创建的采购订单数量
     * @return 今日订单数
     */
    long countToday();

    /**
     * 获取指定天数内的每日采购订单数量统计
     * @param days 天数
     * @return 统计列表
     */
    List<DailyPurchaseOrderCountVO> getDailyPurchaseOrderCount(int days);

    /**
     * 按订单状态分组统计数量
     * @return Map<状态码, 数量>
     */
    Map<Integer, Long> countByStatus();
}