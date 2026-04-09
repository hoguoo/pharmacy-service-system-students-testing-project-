package com.pharmacy.system.entity.vo;



import lombok.Data;
import java.time.LocalDate;

/**
 * 每日采购订单数量统计VO
 */
@Data
public class DailyPurchaseOrderCountVO {
    /**
     * 日期
     */
    private LocalDate date;

    /**
     * 数量
     */
    private Long count;
}