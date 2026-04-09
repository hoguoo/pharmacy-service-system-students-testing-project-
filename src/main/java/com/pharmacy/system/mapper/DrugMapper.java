package com.pharmacy.system.mapper;

import com.pharmacy.system.entity.Drug;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import lombok.Data;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.util.List;

/**
 * <p>
 * 药品表 Mapper 接口
 * </p>
 *
 * @author lazhu
 * @since 2026-01-07
 */
public interface DrugMapper extends BaseMapper<Drug> {

    /**
     * 物理删除药品（真正从数据库删除）
     */
    int physicalDeleteById(@Param("id") Long id);

    /**
     * 根据ID查询药品（包括已逻辑删除的记录）
     */
    Drug selectByIdIncludeDeleted(@Param("id") Long id);
    int restoreDrug(@Param("id") Long id);
    int deductStock(@Param("drugId") Long drugId,
                    @Param("quantity") Integer quantity,
                    @Param("oldVersion") Integer oldVersion);

    // 批量扣减药品库存
    void batchDeductStocks(@Param("list") List<DrugDeductParam> params);

    // 检查库存是否充足
    boolean checkStockEnough(@Param("drugId") Long drugId,
                             @Param("requiredQuantity") Integer requiredQuantity);

    @Data
    class DrugDeductParam {
        private Long drugId;
        private Integer quantity;
        private Integer oldVersion;
    }
    /**
     * 查询所有未删除药品的库存总价值
     * @return 总价值
     */
    @Select("SELECT COALESCE(SUM(stock_quantity * unit_price), 0) FROM drug WHERE is_deleted = 0")
    BigDecimal selectTotalStockValue();
}
