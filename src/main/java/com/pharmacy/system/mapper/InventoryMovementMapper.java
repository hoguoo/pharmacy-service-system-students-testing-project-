package com.pharmacy.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pharmacy.system.entity.InventoryMovement;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

/**
* @author lazhu
* @description 针对表【inventory_movement】的数据库操作Mapper
* @createDate 2026-01-13 15:48:20
* @Entity generator.InventoryMovement
*/
public interface InventoryMovementMapper extends BaseMapper<InventoryMovement> {

    int deleteByPrimaryKey(Long id);

    int insert(InventoryMovement record);

    int insertSelective(InventoryMovement record);

    InventoryMovement selectByPrimaryKey(Long id);

    int updateByPrimaryKeySelective(InventoryMovement record);

    int updateByPrimaryKey(InventoryMovement record);
    /**
     * 根据批次ID查询库存变动记录
     */
    List<InventoryMovement> selectMovementsByBatchId(@Param("batchId") Long batchId);

    /**
     * 根据批次ID汇总库存变动
     */
    Map<String, Object> selectMovementSummaryByBatchId(@Param("batchId") Long batchId);
}
