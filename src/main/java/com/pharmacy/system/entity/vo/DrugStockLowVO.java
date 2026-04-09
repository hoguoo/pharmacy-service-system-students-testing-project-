package com.pharmacy.system.entity.vo;



import lombok.Data;
import java.math.BigDecimal;

/**
 * 低库存药品VO
 */
@Data
public class DrugStockLowVO {
    /**
     * 药品ID
     */
    private Long drugId;

    /**
     * 药品编码
     */
    private String drugCode;

    /**
     * 药品名称
     */
    private String drugName;

    /**
     * 规格
     */
    private String specification;

    /**
     * 单位
     */
    private String unit;

    /**
     * 当前总库存
     */
    private Integer stockQuantity;

    /**
     * 安全库存
     */
    private Integer safetyStock;

    /**
     * 单价
     */
    private BigDecimal unitPrice;
}