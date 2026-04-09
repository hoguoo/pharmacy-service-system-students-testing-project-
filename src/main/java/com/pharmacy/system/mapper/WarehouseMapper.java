package com.pharmacy.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pharmacy.system.entity.Warehouse;
import com.pharmacy.system.entity.WarehouseTransfer;
import com.pharmacy.system.entity.query.WarehouseQuery;
import com.pharmacy.system.entity.vo.WarehouseStockSummaryVO;
import com.pharmacy.system.entity.vo.WarehouseCapacityVO;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

public interface WarehouseMapper extends BaseMapper<Warehouse> {

    // 分页查询仓库列表
    IPage<Warehouse> selectWarehousePage(Page<Warehouse> page, @Param("query") WarehouseQuery query);

    // 根据仓库编码查询
    Warehouse selectByWarehouseCode(@Param("warehouseCode") String warehouseCode);

    // 查询可用仓库（状态正常且有容量的仓库）
    List<Warehouse> selectAvailableWarehouses();

    // 查询仓库容量信息
    WarehouseCapacityVO selectWarehouseCapacity(@Param("warehouseId") Long warehouseId);

    // 查询仓库库存汇总
    WarehouseStockSummaryVO selectWarehouseStockSummary(@Param("warehouseId") Long warehouseId);

    // 更新仓库当前库存数量（通过触发器自动更新）
    int updateCurrentQuantity(@Param("warehouseId") Long warehouseId, @Param("quantityChange") Integer quantityChange);

    // 检查仓库容量是否足够
    int checkWarehouseCapacity(@Param("warehouseId") Long warehouseId, @Param("requiredCapacity") Integer requiredCapacity);

    // 查询所有仓库的容量使用情况
    List<WarehouseCapacityVO> selectAllWarehouseCapacity();
    /**
     * 根据批次数据刷新仓库药品库存表
     *
     * @param warehouseId 仓库ID（可选，为空则刷新所有仓库）
     * @param drugId 药品ID（可选，为空则刷新所有药品）
     * @return 插入的记录数
     */
    int refreshWarehouseStockFromBatches(@Param("warehouseId") Long warehouseId,
                                         @Param("drugId") Long drugId);

    /**
     * 更新仓库总库存
     *
     * @return 更新的仓库数
     */
    int updateWarehouseTotalStock();

    /**
     * 分析库存差异
     *
     * @return 差异列表
     */
    List<Map<String, Object>> analyzeStockDifferences();
    @Select("SELECT * FROM warehouse_transfer WHERE transfer_no = #{transferNo} AND is_deleted = 0")
    WarehouseTransfer selectByTransferNo(String transferNo);
    /**
     * 删除仓库中无有效批次的药品库存记录
     * @param warehouseId 仓库ID（可选）
     * @param drugId 药品ID（可选）
     * @return 删除的记录数
     */
    int deleteInvalidStockRecords(@Param("warehouseId") Long warehouseId, @Param("drugId") Long drugId);

}