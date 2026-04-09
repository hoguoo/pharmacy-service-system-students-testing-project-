package com.pharmacy.system.entity.vo;


import lombok.Data;

/**
 * 预警类型统计VO
 */
@Data
public class WarningTypeCountVO {
    /**
     * 预警类型（1-总库存级预警-低于安全库存，2-总库存级预警-高于最大库存，3-总库存级预警-缺货，4-总库存级预警-接近安全库存，5-总库存级预警-低于最小库存，
     *          6-批次已过期，7-批次即将过期(30天内)，8-批次长期即将过期(90天内)，
     *          9-数据不一致，10-仓库超容，11-仓库即将满容，12-仓库接近满容，13-仓库级药品库存预警）
     */
    private Byte warningType;

    /**
     * 预警类型描述
     */
    private String warningTypeDesc;

    /**
     * 数量
     */
    private Long count;
}