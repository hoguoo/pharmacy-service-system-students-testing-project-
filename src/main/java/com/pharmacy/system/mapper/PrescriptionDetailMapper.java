package com.pharmacy.system.mapper;

import com.pharmacy.system.entity.PrescriptionDetail;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import com.pharmacy.system.entity.dto.DailyUsageDTO;
/**
* @author lazhu
* @description 针对表【prescription_detail(处方明细表)】的数据库操作Mapper
* @createDate 2026-01-21 09:41:27
* @Entity generator.PrescriptionDetail
*/
public interface PrescriptionDetailMapper extends BaseMapper<PrescriptionDetail>{

    int deleteByPrimaryKey(Long id);

    int insert(PrescriptionDetail record);

    int insertSelective(PrescriptionDetail record);

    PrescriptionDetail selectByPrimaryKey(Long id);

    int updateByPrimaryKeySelective(PrescriptionDetail record);

    int updateByPrimaryKey(PrescriptionDetail record);
    // 根据处方ID查询明细
    List<PrescriptionDetail> selectByPrescriptionId(@Param("prescriptionId") Long prescriptionId);

    // 批量插入处方明细
    int insertBatch(@Param("list") List<PrescriptionDetail> details);

    // 更新批次信息
    int updateBatchInfo(
            @Param("id") Long id,
            @Param("batchId") Long batchId,
            @Param("batchNumber") String batchNumber,
            @Param("expiryDate") LocalDate expiryDate,
            @Param("batchRemark") String batchRemark);

    // 根据处方ID获取药品ID列表
    List<Long> selectDrugIdsByPrescriptionId(@Param("prescriptionId") Long prescriptionId);

    // 计算处方总金额
    BigDecimal calculateTotalAmount(@Param("prescriptionId") Long prescriptionId);

    // 检查处方明细中是否有药品
    Boolean checkHasDrug(@Param("prescriptionId") Long prescriptionId, @Param("drugId") Long drugId);
    @Select("SELECT DATE(created_time) AS date, SUM(quantity) AS quantity " +
            "FROM prescription_detail " +
            "WHERE drug_id = #{drugId} AND created_time >= DATE_SUB(CURDATE(), INTERVAL #{days} DAY) " +
            "GROUP BY DATE(created_time) " +
            "ORDER BY date ASC")
    List<DailyUsageDTO> getDailyUsage(@Param("drugId") Long drugId, @Param("days") int days);
    List<DailyUsageDTO> getDailyUsageBatch(@Param("drugIds") List<Long> drugIds, @Param("days") int days);
}
