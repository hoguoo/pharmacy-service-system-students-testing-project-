package com.pharmacy.system.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pharmacy.system.entity.Drug;
import com.pharmacy.system.entity.dto.DrugWarningDTO;
import com.pharmacy.system.entity.query.DrugWarningQuery;
import com.pharmacy.system.entity.vo.WarningTypeCountVO;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * 药品预警服务接口
 */
public interface DrugWarningService {

    IPage<DrugWarningDTO> pageQuery(DrugWarningQuery query);
    boolean processWarning(Long warningId);
    Map<String, Object> getWarningStatistics(Long drugId, Integer warningType, Boolean onlyUnprocessed);

    void checkAllBatchesExpiryWarning();
    IPage<DrugWarningDTO> getDrugWarnings(Long drugId, Boolean onlyUnprocessed, Integer pageNum, Integer pageSize);

    /**
     * 检查药品库存预警
     * @param drug 药品信息
     * @param oldStockQuantity 变动前库存
     * @param newStockQuantity 变动后库存
     */
    void checkInventoryWarning(Drug drug, Integer oldStockQuantity, Integer newStockQuantity);

    /**
     * 检查批次过期预警
     * @param drugId 药品ID
     */
    void checkBatchExpiryWarning(Long drugId);

    /**
     * 检查所有药品的库存预警（定时任务用）
     */
    void checkAllDrugsWarning();

    /**
     * 处理预警（标记为已处理）
     * @param warningId 预警ID
     * @param processRemark 处理备注
     */
    void processWarning(Long warningId, String processRemark);
    // 在 DrugWarningService.java 中添加以下方法：

    /**
     * 检查药品批次与主表数据一致性并生成预警
     * @param drugId 药品ID，如果为空则检查所有药品
     */
    @Transactional(rollbackFor = Exception.class)
    void checkAndCreateConsistencyWarning(Long drugId);

    /**
     * 刷新所有预警（避免重复预警）
     */
    @Transactional(rollbackFor = Exception.class)
    void refreshAllWarningsAndCreate();
    /**
     * 检查仓库容量预警
     */
    void checkWarehouseCapacityWarning();

    /**
     * 刷新仓库容量预警
     */
    void refreshWarehouseCapacityWarnings();
    void recheckWarnings(Long drugId);
    /**
     * 统计所有预警数量（包括已处理）
     * @return 预警总数
     */
    long countAll();

    /**
     * 统计未处理预警数量
     * @return 未处理预警数
     */
    long countUnprocessed();

    /**
     * 按预警类型分组统计数量
     * @param onlyUnprocessed 是否仅统计未处理
     * @return 统计列表
     */
    List<WarningTypeCountVO> countByType(boolean onlyUnprocessed);

    void checkWarehouseLowStock(Drug drug, Long warehouseId, Integer oldStock, Integer newStock);
}