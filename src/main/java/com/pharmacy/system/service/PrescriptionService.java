// src/main/java/com/pharmacy/system/service/PrescriptionService.java
package com.pharmacy.system.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.pharmacy.system.entity.Prescription;
import com.pharmacy.system.entity.PrescriptionDetail;
import com.pharmacy.system.entity.dto.CreatePrescriptionDTO;
import com.pharmacy.system.entity.dto.PrescriptionReturnDTO;
import com.pharmacy.system.entity.vo.DailyPrescriptionCountVO;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface PrescriptionService extends IService<Prescription> {

    Prescription createPrescription(CreatePrescriptionDTO dto);

    Page<Prescription> pageByCondition(Integer current, Integer size,
                                       String prescriptionNo, String patientName,
                                       Integer status, Long doctorId,
                                       LocalDate startDate, LocalDate endDate);

    Prescription getPrescriptionWithDetails(Long id);

    List<PrescriptionDetail> getDetailsByPrescriptionId(Long prescriptionId);

    void submitReview(Long id);

    void approve(Long id, Long pharmacistId, String remark);

    void reject(Long id, Long pharmacistId, String reason);

    void dispense(Long id, Long pharmacistId);

    void cancel(Long id, String reason);

    List<Prescription> getPendingReviewList();

    List<Prescription> getReadyToDispenseList();

    List<Prescription> getByPatientName(String patientName);

    List<Prescription> getByDoctorId(Long doctorId);

    Map<String, Object> countByDateRange(LocalDate startDate, LocalDate endDate);

    Map<String, Object> countTodayPrescriptions();

    void updateTotalAmount(Long prescriptionId);

    boolean canDispense(Long id);

    BigDecimal getPrescriptionAmount(Long id);

    Prescription copyPrescription(Long sourceId);

    void batchUpdateStatus(List<Long> ids, Integer status);

    List<Long> getDrugIdsByPrescription(Long prescriptionId);

    Map<Integer, Long> countByStatus();
    /**
     * 统计今日创建的处方数量
     * @return 今日处方数
     */
    long countToday();

    /**
     * 获取指定天数内的每日处方数量统计
     * @param days 天数（例如7）
     * @param statusList 处方状态列表，为null则统计所有状态
     * @return 统计列表
     */
    List<DailyPrescriptionCountVO> getDailyPrescriptionCount(int days, List<Integer> statusList);
    // com.pharmacy.system.service.PrescriptionService.java
    void processReturn(PrescriptionReturnDTO dto, Long operatorId, String operatorName);
}