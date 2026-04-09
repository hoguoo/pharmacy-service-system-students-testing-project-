// src/main/java/com/pharmacy/system/service/PrescriptionDetailService.java
package com.pharmacy.system.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.pharmacy.system.entity.PrescriptionDetail;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface PrescriptionDetailService extends IService<PrescriptionDetail> {

    List<PrescriptionDetail> getDetailsByPrescriptionId(Long prescriptionId);

    List<PrescriptionDetail> getDetailsByDrugId(Long drugId);

    List<Long> getDrugIdsByPrescriptionId(Long prescriptionId);

    BigDecimal getTotalQuantityByDrugAndDate(Long drugId, LocalDate date);

}