package com.pharmacy.system.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.pharmacy.system.common.Result;
import com.pharmacy.system.entity.Warehouse;
import com.pharmacy.system.entity.WarehouseDrugStock;
import com.pharmacy.system.entity.dto.WarehouseStockUpdateRequest;
import com.pharmacy.system.entity.dto.WarehouseTransferRequest;
import com.pharmacy.system.entity.query.WarehouseQuery;
import com.pharmacy.system.entity.query.WarehouseStockQuery;
import com.pharmacy.system.entity.query.WarehouseTransferQuery;
import com.pharmacy.system.entity.request.WarehouseTransferUpdateRequest;
import com.pharmacy.system.entity.vo.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public interface WarehouseService extends IService<Warehouse> {

    // 仓库管理
    IPage<Warehouse> getWarehousePage(WarehouseQuery query);
    Warehouse getWarehouseByCode(String warehouseCode);
    boolean saveWarehouse(Warehouse warehouse);
    boolean updateWarehouse(Warehouse warehouse);
    boolean deleteWarehouse(Long id);
    boolean checkWarehouseCodeExists(String warehouseCode, Long excludeId);

    // 仓库库存管理
    IPage<WarehouseDrugStockVO> getWarehouseStockPage(WarehouseStockQuery query);
    WarehouseDrugStockVO getWarehouseStock(Long warehouseId, Long drugId);
    boolean updateWarehouseStock(WarehouseStockUpdateRequest request);
    boolean batchUpdateWarehouseStock(List<WarehouseStockUpdateRequest> requests);
    List<WarehouseDrugStockVO> getBelowSafetyStock(Long warehouseId);
    List<WarehouseDrugStockVO> getAboveMaxStock(Long warehouseId);
    Map<String, Object> getWarehouseStockSummary(Long warehouseId);
    BigDecimal calculateWarehouseStockValue(Long warehouseId);

    // 仓库调配管理
    IPage<WarehouseTransferVO> getTransferPage(WarehouseTransferQuery query);
    WarehouseTransferVO createTransfer(WarehouseTransferRequest request);
    boolean executeTransfer(Long transferId);
    boolean cancelTransfer(Long transferId, String reason);
    boolean completeTransfer(Long transferId);
    List<WarehouseTransferVO> getPendingTransfers();

    // 容量监控
    Map<String, Object> getWarehouseCapacity(Long warehouseId);
    List<Map<String, Object>> getAllWarehouseCapacity();
    boolean checkCapacity(Long warehouseId, Integer requiredCapacity);

    // 库存分布查询
    List<Map<String, Object>> getDrugStockDistribution(Long drugId);

    // 与药品模块交互

    boolean adjustStockFromBatchChange(Long warehouseId, Long drugId, Long batchId, Integer quantityChange);
    /**
     * 根据批次数据刷新仓库药品库存表
     *
     * @param warehouseId 仓库ID（可选，为空则刷新所有仓库）
     * @param drugId 药品ID（可选，为空则刷新所有药品）
     */
    void refreshWarehouseStockFromBatches(Long warehouseId, Long drugId);

    /**
     * 分析仓库库存与批次库存的差异
     *
     * @return 差异统计信息
     */
    List<Map<String, Object>> analyzeStockDifferences();
    // 在现有接口中添加
    List<WarehouseDrugStock> getLowSafetyStockList();
    List<Long> getAllNormalWarehouseIds();
    WarehouseTransferVO getTransferByNo(String transferNo);
    /**
     * 获取所有仓库的容量使用情况
     */
    List<WarehouseCapacityVO> getWarehouseCapacityList();

    /**
     * 计算所有仓库的平均使用率
     */
    Double calculateAvgUsageRate();

    /**
     * 获取库存最低的前N个药品（按所有仓库总库存升序）
     * @param limit 数量限制
     * @return 药品库存VO列表
     */
    List<DrugStockLowVO> getLowStockDrugs(int limit);
    /**
     * 根据ID查询调配单详情
     * @param transferId 调配单ID
     * @return 调配单详情VO
     */
    WarehouseTransferVO getTransferDetail(Long transferId);
    /**
     * 更新调配单（仅允许待执行状态）
     * @param transferId 调配单ID
     * @param request 更新请求
     * @return 是否成功
     */
    boolean updateTransfer(Long transferId, WarehouseTransferUpdateRequest request);

    List<TransferSuggestionVO> getTransferSuggestions();
}