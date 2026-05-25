package com.pharmacy.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pharmacy.system.entity.PurchaseOrder;
import com.pharmacy.system.entity.PurchaseOrderDetail;
import com.pharmacy.system.entity.dto.DailyUsageDTO;
import com.pharmacy.system.entity.vo.DailyPurchaseOrderCountVO;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;
import java.util.Map;

/**
* @author lazhu
* @description 针对表【purchase_order(采购订单表)】的数据库操作Mapper
* @createDate 2026-02-27 09:21:20
* @Entity generator.PurchaseOrder
*/
public interface PurchaseOrderMapper extends BaseMapper<PurchaseOrder> {

    int deleteByPrimaryKey(Long id);

    int insert(PurchaseOrder record);

    int insertSelective(PurchaseOrder record);

    PurchaseOrder selectByPrimaryKey(Long id);

    int updateByPrimaryKeySelective(PurchaseOrder record);

    int updateByPrimaryKey(PurchaseOrder record);
    /**
     * 获取当天最大订单序号（用于生成订单号）
     * @param datePrefix 日期前缀，如 "PO20250226"
     * @return 当前最大序号，若没有则返回0
     */
    @Select("SELECT COALESCE(MAX(CAST(SUBSTRING(order_no, 11) AS SIGNED)), 0) FROM purchase_order " +
            "WHERE order_no LIKE CONCAT(#{datePrefix}, '%')")
    Integer getMaxOrderSeqForToday(@Param("datePrefix") String datePrefix);
    /**
     * 按天统计采购订单数量
     * @param days 最近天数
     * @return 统计列表
     */
    List<DailyPurchaseOrderCountVO> selectDailyCount(@Param("days") int days);

    /**
     * 按状态统计订单数量
     * @return 包含 status 和 count 的 map 列表
     */
    List<Map<String, Object>> selectStatusCount();
    // PurchaseOrderMapper.java
    @Update("INSERT INTO order_seq (seq_key, current_value) VALUES (#{key}, 1) " +
            "ON DUPLICATE KEY UPDATE current_value = LAST_INSERT_ID(current_value + 1)")
    void incrementSeq(@Param("key") String key);

    @Select("SELECT LAST_INSERT_ID()")
    int getLastInsertId();

}
