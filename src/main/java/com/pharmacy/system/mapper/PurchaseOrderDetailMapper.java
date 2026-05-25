package com.pharmacy.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pharmacy.system.entity.PrescriptionDetail;
import com.pharmacy.system.entity.PurchaseOrderDetail;
import com.pharmacy.system.entity.dto.DailyUsageDTO;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
* @author lazhu
* @description 针对表【purchase_order_detail(采购订单明细表)】的数据库操作Mapper
* @createDate 2026-02-27 09:29:49
* @Entity generator.PurchaseOrderDetail
*/
public interface PurchaseOrderDetailMapper extends BaseMapper<PurchaseOrderDetail> {

    int deleteByPrimaryKey(Long id);

    int insert(PurchaseOrderDetail record);

    int insertSelective(PurchaseOrderDetail record);

    PurchaseOrderDetail selectByPrimaryKey(Long id);

    int updateByPrimaryKeySelective(PurchaseOrderDetail record);

    int updateByPrimaryKey(PurchaseOrderDetail record);

    /**
     * 根据订单ID查询明细列表
     */
    @Select("SELECT * FROM purchase_order_detail WHERE order_id = #{orderId}")
    List<PurchaseOrderDetail> selectByOrderId(@Param("orderId") Long orderId);

    /**
     * 批量更新已收货数量（用于部分收货）
     */
    @Update("UPDATE purchase_order_detail SET received_quantity = #{receivedQuantity}, " +
            "update_time = NOW() WHERE id = #{id}")
    int updateReceivedQuantity(@Param("id") Long id, @Param("receivedQuantity") Integer receivedQuantity);

}
