package com.pharmacy.system.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.pharmacy.system.entity.Drug;
import com.pharmacy.system.entity.StockUpdateRequest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

public interface DrugService extends IService<Drug> {
    boolean isDrugCodeExists(String drugCode);
    Drug getDrugById(Long id);
    boolean checkDrugExists(Long id);

    IPage<Drug> pageQuery(Page<Drug> page, String name, Byte drugType,
                          Byte prescriptionType, Byte status, Integer isDeleted, String sort);

    @Transactional(rollbackFor = Exception.class)
    boolean updateStockById(Long id, Integer newStockQuantity,Long batchId,Long warehouseId);

    @Transactional(rollbackFor = Exception.class)
    boolean updateStockBatch(List<StockUpdateRequest> stockUpdates);

    @Transactional(rollbackFor = Exception.class)
    boolean deleteById(Long id);

    @Transactional(rollbackFor = Exception.class)
    boolean addDrug(Drug drug);

    @Transactional(rollbackFor = Exception.class)
    boolean addDrugBatch(List<Drug> drugs);
    @Transactional(rollbackFor = Exception.class)
    boolean physicalDeleteById(Long id, String reason);
    @Transactional(rollbackFor = Exception.class)
    boolean updateDrug(Drug drug);
    @Transactional(rollbackFor = Exception.class)
    boolean restoreDeletedDrug(Long id);
    /**
     * 计算所有药品库存总价值
     * @return 总价值
     */
    BigDecimal calculateTotalStockValue();
}