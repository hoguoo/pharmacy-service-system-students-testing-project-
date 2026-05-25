package com.pharmacy.system.mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pharmacy.system.entity.DrugBatch;
import com.pharmacy.system.entity.InventoryCheck;
import com.pharmacy.system.entity.InventoryCheckDetail;
import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import com.pharmacy.system.entity.dto.DrugBatchDTO;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

@Mapper
public interface DrugBatchMapper extends BaseMapper<DrugBatch> {

    // 不需要自定义注解方法，BaseMapper已提供所有基础CRUD
    // Service层使用Lambda表达式进行复杂查询
    int insertOrUpdate(@Param("batch") DrugBatch batch);
    /**
     * 查询库存不足批次（库存小于安全库存）
     * @return 库存不足批次列表
     */
    List<DrugBatchDTO> selectLowStockBatches();

    /**
     * 查询库存不足批次（库存小于安全库存）包含完整的药品和仓库信息
     * @return 库存不足批次DTO列表
     */
    List<DrugBatchDTO> selectLowStockBatchesWithDetails();
    /**
     * 根据追溯码前缀查询批次信息
     */
    DrugBatch selectByTraceCodePrefix(@Param("traceCodePrefix") String traceCodePrefix);

    /**
     * 根据批次ID查询批次及关联信息
     */
    Map<String, Object> selectBatchWithDetails(@Param("batchId") Long batchId);
    // 查询药品可用批次（先进先出）
    List<DrugBatch> selectAvailableBatchesByDrug(@Param("drugId") Long drugId,
                                                 @Param("limit") Integer limit);

    // 扣减单个批次库存
    int deductBatchStock(@Param("batchId") Long batchId,
                         @Param("quantity") Integer quantity,
                         @Param("oldVersion") Integer oldVersion);
    int updateByPrimaryKeySelective(DrugBatch record);
    // 批量扣减批次库存
    void batchDeductStocks(@Param("list") List<BatchDeductParam> params);
    int insertSelective(DrugBatch record);
    // 获取可用批次总库存
    Integer getTotalAvailableStock(@Param("drugId") Long drugId);

    @Data
    class BatchDeductParam {
        private Long batchId;
        private Integer quantity;
        private Integer oldVersion;
    }
}

