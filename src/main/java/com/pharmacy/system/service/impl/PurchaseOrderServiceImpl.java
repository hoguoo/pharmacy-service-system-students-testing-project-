package com.pharmacy.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.pharmacy.system.common.BusinessException;
import com.pharmacy.system.common.utils.SecurityUtil;
import com.pharmacy.system.entity.Drug;
import com.pharmacy.system.entity.request.BatchCreateRequest;
import com.pharmacy.system.entity.vo.DailyPurchaseOrderCountVO;
import com.pharmacy.system.mapper.PrescriptionDetailMapper;
import com.pharmacy.system.mapper.WarehouseDrugStockMapper;
import com.pharmacy.system.service.*;
import com.pharmacy.system.entity.DrugBatch;
import com.pharmacy.system.entity.dto.*;
import com.pharmacy.system.entity.PurchaseOrder;
import com.pharmacy.system.entity.PurchaseOrderDetail;
import com.pharmacy.system.common.enums.PurchaseOrderStatus;
import com.pharmacy.system.mapper.PurchaseOrderDetailMapper;
import com.pharmacy.system.mapper.PurchaseOrderMapper;
import com.pharmacy.system.entity.WarehouseDrugStock;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class PurchaseOrderServiceImpl extends ServiceImpl<PurchaseOrderMapper, PurchaseOrder> implements PurchaseOrderService {

    private final PurchaseOrderDetailMapper detailMapper;
    private final DrugService drugService;
    private final DrugBatchService drugBatchService;
    private final WarehouseService warehouseService;
    private final PurchaseOrderMapper purchaseOrderMapper;
    @Autowired
    private PurchasePredictionClient predictionClient;

    @Autowired
    private WarehouseDrugStockMapper warehouseDrugStockMapper;

    @Autowired
    private PrescriptionDetailMapper prescriptionDetailMapper;
    // 生成订单号用的锁对象
    private final Object orderNoLock = new Object();
/*
采购建议生成逻辑需要改为：决策基于药品总库存（所有仓库库存之和），但生成建议时按仓库分开展示。具体做法：

    先获取所有仓库药品库存记录（不限于低库存），按药品聚合计算总库存和总安全库存（各仓库安全库存之和）。

    对每个药品，基于总库存和总安全库存（以及预测用量）判断是否需要采购，计算总建议量。

    如果需要采购，则对该药品的每个仓库，如果该仓库库存低于其安全库存，生成一条采购建议，建议量 = 该仓库的安全库存 - 当前库存（即该仓库的缺货量），并附带 warehouseId。
 */
@Override
public List<PurchaseSuggestionDTO> generateSuggestions() {
    // 1. 获取所有仓库药品库存记录（不限于低库存）
    List<WarehouseDrugStock> allStocks = warehouseDrugStockMapper.selectList(new LambdaQueryWrapper<>());
    if (allStocks.isEmpty()) {
        return Collections.emptyList();
    }

    // 2. 按药品聚合总库存、总安全库存，并记录每个仓库的详细信息
    Map<Long, DrugAggregate> drugMap = new HashMap<>();
    Map<Long, List<WarehouseDrugStock>> drugWarehouseMap = new HashMap<>();

    for (WarehouseDrugStock stock : allStocks) {
        Long drugId = stock.getDrugId();
        DrugAggregate agg = drugMap.computeIfAbsent(drugId, k -> new DrugAggregate());

        // 从药品表获取完整信息
        Drug drug = drugService.getById(drugId);
        if (drug == null || drug.getIsDeleted() == 1) {
            continue;
        }

        // 聚合总库存
        agg.addStock(stock.getStockQuantity());
        // 聚合总安全库存（各仓库安全库存之和）
        Integer safety = stock.getSafetyStock() != null ? stock.getSafetyStock() : 0;
        agg.addSafetyStock(safety);
        // 记录药品基本信息
        agg.setDrugCode(drug.getDrugCode());
        agg.setDrugName(drug.getName());
        agg.setSpecification(drug.getSpecification());
        agg.setUnit(drug.getUnit());
        agg.setUnitPrice(drug.getUnitPrice());

        // 记录每个仓库的库存和安全库存
        drugWarehouseMap.computeIfAbsent(drugId, k -> new ArrayList<>()).add(stock);
    }

    // 3. 对每个药品生成采购建议（先基于总库存决策，再按仓库拆分）
    List<PurchaseSuggestionDTO> suggestions = new ArrayList<>();
    int historyDays = 30;
    int leadTime = 7;

    for (Map.Entry<Long, DrugAggregate> entry : drugMap.entrySet()) {
        Long drugId = entry.getKey();
        DrugAggregate agg = entry.getValue();

        // 计算总库存和总安全库存
        int totalStock = agg.getTotalStock();
        int totalSafetyStock = agg.getTotalSafetyStock();

        // 获取历史用量并预测
        List<DailyUsageDTO> rawUsage = prescriptionDetailMapper.getDailyUsage(drugId, historyDays);
        List<Integer> fullUsage = fillMissingDays(rawUsage, historyDays);
        double predictedUsage = 0.0;
        try {
            predictedUsage = predictionClient.predictUsage(drugId, fullUsage, leadTime);
        } catch (Exception e) {
            log.warn("预测服务调用失败，药品ID: {}, 错误: {}", drugId, e.getMessage());
        }

        // 总建议量 = max(总安全库存 - 总库存, 预测用量 - 总库存, 0)
        int suggestedBySafety = Math.max(0, totalSafetyStock - totalStock);
        int suggestedByPrediction = (int) Math.max(0, predictedUsage - totalStock);
        int totalSuggested = Math.max(suggestedBySafety, suggestedByPrediction);

        if (totalSuggested == 0) {
            continue; // 总库存足够，无需采购
        }

        // 获取该药品各仓库的库存记录
        List<WarehouseDrugStock> warehouseStocks = drugWarehouseMap.getOrDefault(drugId, Collections.emptyList());

        // 对每个仓库生成建议（仅对缺货仓库）
        for (WarehouseDrugStock stock : warehouseStocks) {
            int currentStock = stock.getStockQuantity() != null ? stock.getStockQuantity() : 0;
            int safetyStock = stock.getSafetyStock() != null ? stock.getSafetyStock() : 0;
            if (currentStock >= safetyStock) {
                continue; // 该仓库库存充足，不生成建议
            }

            int deficit = safetyStock - currentStock; // 该仓库缺货量

            PurchaseSuggestionDTO dto = new PurchaseSuggestionDTO();
            dto.setDrugId(drugId);
            dto.setWarehouseId(stock.getWarehouseId());   // 关联仓库
            dto.setDrugCode(agg.getDrugCode());
            dto.setDrugName(agg.getDrugName());
            dto.setSpecification(agg.getSpecification());
            dto.setUnit(agg.getUnit());
            dto.setCurrentStock(currentStock);
            dto.setSafetyStock(safetyStock);
            dto.setSuggestedQuantity(deficit);            // 建议采购该仓库的缺货量
            dto.setUnitPrice(agg.getUnitPrice());
            dto.setPredictedUsage(predictedUsage);

            suggestions.add(dto);
        }
    }

    return suggestions;
}

    /**
     * 将数据库查询的每日用量列表补全为连续N天的列表（缺省填0）
     */
    private List<Integer> fillMissingDays(List<DailyUsageDTO> rawUsage, int days) {
        Map<LocalDate, Integer> usageMap = new HashMap<>();
        for (DailyUsageDTO du : rawUsage) {
            usageMap.put(du.getDate(), du.getQuantity());
        }
        List<Integer> result = new ArrayList<>(days);
        LocalDate today = LocalDate.now();
        for (int i = days - 1; i >= 0; i--) {
            LocalDate date = today.minusDays(i);
            result.add(usageMap.getOrDefault(date, 0));
        }
        return result;
    }

    /**
     * 内部聚合类（用于按药品聚合库存信息）
     */
    private static class DrugAggregate {
        // getters and setters
        @Setter
        @Getter
        private String drugCode;
        @Setter
        @Getter
        private String drugName;
        @Setter
        @Getter
        private String specification;
        @Setter
        @Getter
        private String unit;
        @Setter
        @Getter
        private BigDecimal unitPrice;
        @Setter
        @Getter
        private Integer totalStock = 0;
        private Integer totalSafetyStock = 0;
        @Getter
        @Setter
        private Integer safetyStock;

        public void addStock(Integer stock) {

            if (stock != null) this.totalStock += stock;
        }
        public void addSafetyStock(Integer safety) {
            if (safety != null) this.totalSafetyStock += safety;
        }

        // getters and setters 需要添加 totalSafetyStock 的 getter/setter
        public Integer getTotalSafetyStock() { return totalSafetyStock; }
        public void setTotalSafetyStock(Integer totalSafetyStock) { this.totalSafetyStock = totalSafetyStock; }

    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PurchaseOrder createOrder(PurchaseOrderCreateDTO createDTO, Long operatorId, String operatorName) {
        // 生成订单号
        String orderNo = generateOrderNo();
        // 计算总金额
        BigDecimal total = BigDecimal.ZERO;
        List<PurchaseOrderDetail> details = new ArrayList<>();
        for (PurchaseOrderCreateDTO.PurchaseOrderDetailItem item : createDTO.getItems()) {
            Drug drug = drugService.getById(item.getDrugId());
            if (drug == null || drug.getIsDeleted() == 1) {
                throw new BusinessException("药品不存在或已删除，ID: " + item.getDrugId());
            }
            PurchaseOrderDetail detail = new PurchaseOrderDetail();
            detail.setDrugId(drug.getId());
            detail.setDrugCode(drug.getDrugCode());
            detail.setDrugName(drug.getName());
            detail.setSpecification(drug.getSpecification());
            detail.setUnit(drug.getUnit());
            detail.setQuantity(item.getQuantity());
            detail.setUnitPrice(item.getUnitPrice());
            detail.setAmount(item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
            detail.setReceivedQuantity(0);
            detail.setRemark(item.getRemark());
            details.add(detail);
            total = total.add(detail.getAmount());
            detail.setWarehouseId(item.getWarehouseId());
        }

        // 创建订单主表
        PurchaseOrder order = new PurchaseOrder();
        order.setOrderNo(orderNo);
        order.setSupplierName(createDTO.getSupplierName());
        order.setSupplierContact(createDTO.getSupplierContact());
        order.setSupplierPhone(createDTO.getSupplierPhone());
        order.setTotalAmount(total);
        order.setStatus(PurchaseOrderStatus.PENDING.getCode());
        order.setExpectedDeliveryTime(createDTO.getExpectedDeliveryTime());
        order.setCreatedBy(operatorId);
        order.setCreatedByName(operatorName);
        order.setRemark(createDTO.getRemark());
        this.save(order);

        // 保存明细
        for (PurchaseOrderDetail detail : details) {
            detail.setOrderId(order.getId());
            detailMapper.insert(detail);
        }
        return order;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PurchaseOrder updateOrder(PurchaseOrderUpdateDTO updateDTO) {
        PurchaseOrder order = this.getById(updateDTO.getId());
        if (order == null || order.getIsDeleted() == 1) {
            throw new BusinessException("采购订单不存在");
        }
        // 只允许修改待处理的订单信息
        if (!Objects.equals(order.getStatus(), PurchaseOrderStatus.PENDING.getCode())) {
            throw new BusinessException("只有待处理的订单可以修改基本信息");
        }
        if (StringUtils.hasText(updateDTO.getSupplierName())) {
            order.setSupplierName(updateDTO.getSupplierName());
        }
        if (StringUtils.hasText(updateDTO.getSupplierContact())) {
            order.setSupplierContact(updateDTO.getSupplierContact());
        }
        if (StringUtils.hasText(updateDTO.getSupplierPhone())) {
            order.setSupplierPhone(updateDTO.getSupplierPhone());
        }
        if (updateDTO.getExpectedDeliveryTime() != null) {
            order.setExpectedDeliveryTime(updateDTO.getExpectedDeliveryTime());
        }
        if (StringUtils.hasText(updateDTO.getRemark())) {
            order.setRemark(updateDTO.getRemark());
        }
        // 如果修改了状态，需校验合法性
        if (updateDTO.getStatus() != null) {
            // 简单校验：不能从已完成/已取消改回
            if (order.getStatus() == PurchaseOrderStatus.COMPLETED.getCode() ||
                    order.getStatus() == PurchaseOrderStatus.CANCELLED.getCode()) {
                throw new BusinessException("已完成或已取消的订单不能修改状态");
            }
            order.setStatus(updateDTO.getStatus());
        }
        this.updateById(order);
        return order;
    }

    @Override
    public IPage<PurchaseOrderDTO> pageQuery(Page<PurchaseOrder> page, String orderNo, String supplierName,
                                             Integer status, String startDate, String endDate) {
        LambdaQueryWrapper<PurchaseOrder> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(StringUtils.hasText(orderNo), PurchaseOrder::getOrderNo, orderNo);
        wrapper.like(StringUtils.hasText(supplierName), PurchaseOrder::getSupplierName, supplierName);
        wrapper.eq(status != null, PurchaseOrder::getStatus, status);
        if (StringUtils.hasText(startDate)) {
            wrapper.ge(PurchaseOrder::getCreateTime, LocalDateTime.parse(startDate + " 00:00:00", DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        }
        if (StringUtils.hasText(endDate)) {
            wrapper.le(PurchaseOrder::getCreateTime, LocalDateTime.parse(endDate + " 23:59:59", DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        }
        wrapper.orderByDesc(PurchaseOrder::getCreateTime);
        IPage<PurchaseOrder> orderPage = this.page(page, wrapper);
        return orderPage.convert(this::convertToDTO);
    }

    @Override
    public PurchaseOrderDTO getOrderDetail(Long orderId) {
        PurchaseOrder order = this.getById(orderId);
        if (order == null || order.getIsDeleted() == 1) {
            throw new BusinessException("采购订单不存在");
        }
        return convertToDTO(order);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelOrder(Long orderId, String reason, Long operatorId, String operatorName) {
        PurchaseOrder order = this.getById(orderId);
        if (order == null || order.getIsDeleted() == 1) {
            throw new BusinessException("采购订单不存在");
        }
        // 只有待处理和已确认的订单可以取消
        if (order.getStatus() != PurchaseOrderStatus.PENDING.getCode() &&
                order.getStatus() != PurchaseOrderStatus.APPROVED.getCode()) {
            throw new BusinessException("只有待处理或已确认的订单可以取消");
        }
        order.setStatus(PurchaseOrderStatus.CANCELLED.getCode());
        order.setCompletionTime(LocalDateTime.now());
        order.setRemark((order.getRemark() == null ? "" : order.getRemark()) + " 取消原因：" + reason);
        this.updateById(order);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approveOrder(Long orderId, Long operatorId, String operatorName) {
        PurchaseOrder order = this.getById(orderId);
        if (order == null || order.getIsDeleted() == 1) {
            throw new BusinessException("采购订单不存在");
        }
        if (order.getStatus() != PurchaseOrderStatus.PENDING.getCode()) {
            throw new BusinessException("只有待处理的订单可以确认");
        }
        order.setStatus(PurchaseOrderStatus.APPROVED.getCode());
        this.updateById(order);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void receiveOrder(PurchaseReceiptDTO receiptDTO, Long operatorId, String operatorName) {
        PurchaseOrder order = this.getById(receiptDTO.getOrderId());
        if (order == null || order.getIsDeleted() == 1) {
            throw new BusinessException("采购订单不存在");
        }
        // 只有已确认的订单可以收货
        if (order.getStatus() != PurchaseOrderStatus.APPROVED.getCode()) {
            throw new BusinessException("只有已确认的订单可以收货");
        }

        // 获取订单所有明细
        List<PurchaseOrderDetail> details = detailMapper.selectByOrderId(order.getId());
        if (details.isEmpty()) {
            throw new BusinessException("订单明细为空，无法收货");
        }

        // 遍历收货明细，逐个处理
        boolean allCompleted = true;
        for (PurchaseReceiptDTO.ReceiptItem item : receiptDTO.getItems()) {
            PurchaseOrderDetail detail = details.stream()
                    .filter(d -> d.getId().equals(item.getDetailId()))
                    .findFirst()
                    .orElseThrow(() -> new BusinessException("收货明细ID不存在: " + item.getDetailId()));

            int toReceive = item.getReceivedQuantity();
            if (toReceive <= 0) {
                throw new BusinessException("收货数量必须大于0");
            }
            int available = detail.getQuantity() - detail.getReceivedQuantity();
            if (toReceive > available) {
                throw new BusinessException("收货数量超过未收数量，明细ID: " + detail.getId());
            }

            // 执行批次入库
            Drug drug = drugService.getById(detail.getDrugId());
            if (drug == null || drug.getIsDeleted() == 1) {
                throw new BusinessException("药品不存在或已删除，ID: " + detail.getDrugId());
            }

            // 生成批次号：如果未提供，自动生成一个（基于订单号+明细ID+序号）
            String batchNumber = item.getBatchNumber();
            if (!StringUtils.hasText(batchNumber)) {
                batchNumber = "PO" + order.getOrderNo() + "-" + detail.getId() + "-" + System.currentTimeMillis();
            }

            // ========== 关键修改：构建 BatchCreateRequest 并调用 ==========
            BatchCreateRequest batchRequest = new BatchCreateRequest();
            batchRequest.setDrugId(drug.getId());
            batchRequest.setBatchNumber(batchNumber);
            batchRequest.setManufactureDate(item.getManufactureDate() != null ? item.getManufactureDate() : LocalDate.now());
            batchRequest.setExpiryDate(item.getExpiryDate());
            batchRequest.setQuantity(toReceive);
            batchRequest.setSupplier(order.getSupplierName());
            batchRequest.setPurchasePrice(detail.getUnitPrice());
            batchRequest.setWarehouseId(getDefaultWarehouseId());
            batchRequest.setRemark(item.getRemark());
            batchRequest.setWarehouseId(detail.getWarehouseId());
            // 调用批次服务创建批次（内部会通过 SecurityUtil 记录操作人）
            drugBatchService.createBatch(batchRequest);
            // ======================================================
            // 更新明细已收数量
            int newReceived = detail.getReceivedQuantity() + toReceive;
            detailMapper.updateReceivedQuantity(detail.getId(), newReceived);

            // 检查该明细是否完成
            if (newReceived < detail.getQuantity()) {
                allCompleted = false;
            }
        }

        // 更新订单状态
        if (allCompleted) {
            order.setStatus(PurchaseOrderStatus.COMPLETED.getCode());
            order.setCompletionTime(LocalDateTime.now());
        } else {
            order.setStatus(PurchaseOrderStatus.PARTIALLY_RECEIVED.getCode());
        }
        this.updateById(order);
    }

    /**
     * 生成订单号：PO + yyyyMMdd + 4位序号（每日重置）
     */
    private String generateOrderNo() {
        synchronized (orderNoLock) {
            String datePrefix = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
            String prefix = "PO" + datePrefix;
            Integer maxSeq = baseMapper.getMaxOrderSeqForToday(prefix);
            int nextSeq = (maxSeq == null ? 0 : maxSeq) + 1;
            return prefix + String.format("%04d", nextSeq);
        }
    }

    /**
     * 获取默认仓库ID（这里简单取第一个可用仓库，实际可能需要配置）
     */
    private Long getDefaultWarehouseId() {
        // 简单实现：从仓库服务获取第一个正常仓库
        List<Long> warehouseIds = warehouseService.getAllNormalWarehouseIds();
        if (warehouseIds.isEmpty()) {
            throw new BusinessException("系统中没有可用的仓库，请先创建仓库");
        }
        return warehouseIds.get(0);
    }

    private PurchaseOrderDTO convertToDTO(PurchaseOrder order) {
        PurchaseOrderDTO dto = new PurchaseOrderDTO();
        dto.setId(order.getId());
        dto.setOrderNo(order.getOrderNo());
        dto.setSupplierName(order.getSupplierName());
        dto.setSupplierContact(order.getSupplierContact());
        dto.setSupplierPhone(order.getSupplierPhone());
        dto.setTotalAmount(order.getTotalAmount());
        dto.setStatus(order.getStatus());
        dto.setStatusDesc(PurchaseOrderStatus.fromCode(order.getStatus()).getDescription());
        dto.setExpectedDeliveryTime(order.getExpectedDeliveryTime());
        dto.setCompletionTime(order.getCompletionTime());
        dto.setCreatedByName(order.getCreatedByName());
        dto.setCreateTime(order.getCreateTime());
        dto.setRemark(order.getRemark());

        // 查询明细
        List<PurchaseOrderDetail> details = detailMapper.selectByOrderId(order.getId());
        List<PurchaseOrderDTO.PurchaseOrderDetailDTO> detailDTOs = details.stream().map(d -> {
            PurchaseOrderDTO.PurchaseOrderDetailDTO dd = new PurchaseOrderDTO.PurchaseOrderDetailDTO();
            dd.setId(d.getId());
            dd.setDrugId(d.getDrugId());
            dd.setDrugCode(d.getDrugCode());
            dd.setDrugName(d.getDrugName());
            dd.setSpecification(d.getSpecification());
            dd.setUnit(d.getUnit());
            dd.setQuantity(d.getQuantity());
            dd.setUnitPrice(d.getUnitPrice());
            dd.setAmount(d.getAmount());
            dd.setReceivedQuantity(d.getReceivedQuantity());
            dd.setRemark(d.getRemark());
            return dd;
        }).collect(Collectors.toList());
        dto.setDetails(detailDTOs);
        return dto;
    }
    @Override
    public long countToday() {
        return purchaseOrderMapper.selectCount(new QueryWrapper<PurchaseOrder>()
                .apply("DATE(create_time) = CURDATE()")
                .eq("is_deleted", 0));
    }

    @Override
    public List<DailyPurchaseOrderCountVO> getDailyPurchaseOrderCount(int days) {
        return purchaseOrderMapper.selectDailyCount(days);
    }

    @Override
    public Map<Integer, Long> countByStatus() {
        List<Map<String, Object>> list = purchaseOrderMapper.selectStatusCount();
        Map<Integer, Long> result = new HashMap<>();
        for (Map<String, Object> map : list) {
            Integer status = (Integer) map.get("status");
            Long count = (Long) map.get("count");
            result.put(status, count);
        }
        return result;
    }
}