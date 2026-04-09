// src/main/java/com/pharmacy/system/entity/query/DrugBatchQuery.java
package com.pharmacy.system.entity.query;

import lombok.Data;
import java.time.LocalDate;

@Data
public class DrugBatchQuery {
    private Integer pageNum = 1;
    private Integer pageSize = 10;
    private String batchNumber;      // 批次号
    private String drugName;         // 药品名称
    private String drugCode;         // 药品编码
    private String supplier;         // 供应商
    private Integer status;          // 状态
    private Integer warningLevel;    // 预警级别：0-正常，1-近效期，2-危险，3-已过期
    private LocalDate startExpiryDate;  // 效期开始
    private LocalDate endExpiryDate;    // 效期结束
    private String orderBy = "create_time";  // 排序字段
    private String orderType = "desc";       // 排序方式
    private Long id;          // 新增
    private Long drugId;
    private Long warehouseId;  // 仓库ID
}