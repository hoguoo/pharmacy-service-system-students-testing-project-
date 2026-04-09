package com.pharmacy.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pharmacy.system.entity.Prescription;
import com.pharmacy.system.entity.PrescriptionDetail;
import com.pharmacy.system.entity.vo.DailyPrescriptionCountVO;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
* @author lazhu
* @description 针对表【prescription(处方主表)】的数据库操作Mapper
* @createDate 2026-01-21 09:41:21
* @Entity generator.Prescription
*/
public interface PrescriptionMapper extends BaseMapper<Prescription> {

    int deleteByPrimaryKey(Long id);

    int insert(Prescription record);

    int insertSelective(Prescription record);

    Prescription selectByPrimaryKey(Long id);

    int updateByPrimaryKeySelective(Prescription record);

    int updateByPrimaryKey(Prescription record);
    // 分页查询处方
    List<Prescription> selectPrescriptionPage(
            @Param("prescriptionNo") String prescriptionNo,
            @Param("patientName") String patientName,
            @Param("status") Integer status,
            @Param("doctorId") Long doctorId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    // 统计今日处方情况
    List<Map<String, Object>> countTodayPrescriptions();

    // 查询待审核处方列表
    List<Prescription> selectPendingReviewList();

    // 查询待发药处方列表
    List<Prescription> selectReadyToDispenseList();

    // 根据患者姓名查询处方
    List<Prescription> selectByPatientName(@Param("patientName") String patientName);

    // 根据医生ID查询处方
    List<Prescription> selectByDoctorId(@Param("doctorId") Long doctorId);

    // 批量更新处方状态
    int batchUpdateStatus(@Param("ids") List<Long> ids, @Param("status") Integer status);

    // 获取处方中的药品ID列表
    List<Long> selectDrugIdsByPrescriptionId(@Param("prescriptionId") Long prescriptionId);

    // 更新处方总金额
    int updateTotalAmount(@Param("prescriptionId") Long prescriptionId);

    // 按状态统计处方数量
    List<Map<String, Object>> countByStatus();

    // 检查处方是否可以发药
    Boolean checkCanDispense(@Param("prescriptionId") Long prescriptionId);

    // 逻辑删除处方
    int logicalDeleteById(@Param("id") Long id, @Param("operatorId") Long operatorId);

    // 恢复已删除的处方
    int restoreById(@Param("id") Long id, @Param("operatorId") Long operatorId);
    /**
     * 按天统计处方数量
     * @param days 最近天数
     * @param statusList 状态过滤
     * @return 统计列表
     */
    List<DailyPrescriptionCountVO> selectDailyCount(@Param("days") int days, @Param("statusList") List<Integer> statusList);
}
