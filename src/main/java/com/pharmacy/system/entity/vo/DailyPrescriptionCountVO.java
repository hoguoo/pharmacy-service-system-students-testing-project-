package com.pharmacy.system.entity.vo;


import lombok.Data;
import java.time.LocalDate;

/**
 * 每日处方数量统计VO
 */
@Data
public class DailyPrescriptionCountVO {
    /**
     * 日期
     */
    private LocalDate date;

    /**
     * 处方状态（1-待审核，2-已审核，3-已驳回，4-已发药，5-已作废）
     */
    private Integer status;

    /**
     * 状态描述
     */
    private String statusDesc;

    /**
     * 数量
     */
    private Long count;
}