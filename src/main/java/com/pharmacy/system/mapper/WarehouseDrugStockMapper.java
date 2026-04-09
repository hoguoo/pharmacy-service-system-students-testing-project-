package com.pharmacy.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pharmacy.system.entity.WarehouseDrugStock;
import com.pharmacy.system.entity.query.WarehouseStockQuery;
import com.pharmacy.system.entity.vo.DrugStockLowVO;
import com.pharmacy.system.entity.vo.WarehouseDrugStockVO;
import com.pharmacy.system.entity.vo.DrugStockDistributionVO;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.util.List;

public interface WarehouseDrugStockMapper extends BaseMapper<WarehouseDrugStock> {

    // 分页查询仓库药品库存
    IPage<WarehouseDrugStockVO> selectWarehouseStockPage(Page<WarehouseDrugStockVO> page, @Param("query") WarehouseStockQuery query);

    // 根据仓库ID和药品ID查询库存
    WarehouseDrugStock selectByWarehouseAndDrug(@Param("warehouseId") Long warehouseId, @Param("drugId") Long drugId);

    // 查询药品在各仓库的库存分布
    List<DrugStockDistributionVO> selectDrugStockDistribution(@Param("drugId") Long drugId);

    // 查询低于安全库存的药品
    List<WarehouseDrugStockVO> selectBelowSafetyStock(@Param("warehouseId") Long warehouseId);

    // 查询高于最大库存的药品
    List<WarehouseDrugStockVO> selectAboveMaxStock(@Param("warehouseId") Long warehouseId);

    // 更新库存数量（乐观锁）
    int updateStockQuantity(@Param("id") Long id,
                            @Param("newQuantity") Integer newQuantity,
                            @Param("oldVersion") Integer oldVersion,
                            @Param("newVersion") Integer newVersion);

    // 增量更新库存数量
    int incrementStockQuantity(@Param("id") Long id,
                               @Param("quantityChange") Integer quantityChange,
                               @Param("oldVersion") Integer oldVersion,
                               @Param("newVersion") Integer newVersion);

    // 批量更新库存
    int batchUpdateStock(@Param("stocks") List<WarehouseDrugStock> stocks);

    // 查询仓库中所有药品库存
    List<WarehouseDrugStock> selectByWarehouseId(@Param("warehouseId") Long warehouseId);

    // 统计仓库药品库存价值
    BigDecimal calculateWarehouseStockValue(@Param("warehouseId") Long warehouseId);

    /**
     * 查询库存最低的前N个药品
     * @param limit 数量限制
     * @return 药品库存VO列表
     */
    List<DrugStockLowVO> selectLowStockDrugs(@Param("limit") int limit);
    /**
     * 锁定库存
     * @param warehouseId 仓库ID
     * @param drugId 药品ID
     * @param quantity 锁定数量
     * @return 影响行数（0表示失败）
     */
    int lockStock(@Param("warehouseId") Long warehouseId, @Param("drugId") Long drugId, @Param("quantity") Integer quantity);

    /**
     * 释放锁定
     * @param warehouseId 仓库ID
     * @param drugId 药品ID
     * @param quantity 释放数量
     * @return 影响行数
     */
    int unlockStock(@Param("warehouseId") Long warehouseId, @Param("drugId") Long drugId, @Param("quantity") Integer quantity);

    /**
     * 完成调配：扣减实际库存并释放锁定
     * @param warehouseId 仓库ID
     * @param drugId 药品ID
     * @param quantity 数量
     * @return 影响行数
     */
    int completeTransferStock(@Param("warehouseId") Long warehouseId, @Param("drugId") Long drugId, @Param("quantity") Integer quantity);

}