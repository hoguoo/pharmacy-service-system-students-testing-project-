package com.pharmacy.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pharmacy.system.entity.WarehouseTransfer;
import com.pharmacy.system.entity.query.WarehouseTransferQuery;
import com.pharmacy.system.entity.vo.WarehouseTransferVO;
import org.apache.ibatis.annotations.Param;
import java.util.List;

public interface WarehouseTransferMapper extends BaseMapper<WarehouseTransfer> {

    // 分页查询调配记录
    IPage<WarehouseTransferVO> selectTransferPage(Page<WarehouseTransferVO> page, @Param("query") WarehouseTransferQuery query);

    // 根据调配单号查询
    WarehouseTransfer selectByTransferNo(@Param("transferNo") String transferNo);

    // 查询待执行的调配记录
    List<WarehouseTransfer> selectPendingTransfers();

    // 更新调配状态
    int updateTransferStatus(@Param("id") Long id,
                             @Param("oldStatus") Byte oldStatus,
                             @Param("newStatus") Byte newStatus);

    // 查询药品的调配历史
    List<WarehouseTransferVO> selectDrugTransferHistory(@Param("drugId") Long drugId,
                                                        @Param("limit") Integer limit);

    // 查询仓库的调配统计
    List<WarehouseTransferVO> selectWarehouseTransferStatistics(@Param("warehouseId") Long warehouseId,
                                                                @Param("days") Integer days);

    // 生成唯一的调配单号
    String generateTransferNo();
}