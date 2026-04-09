package com.pharmacy.system.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pharmacy.system.entity.Drug;
import com.pharmacy.system.entity.DrugChangeLog;
import com.pharmacy.system.entity.dto.DrugChangeLogDTO;
import com.pharmacy.system.entity.vo.DrugSnapshotVO;

import java.time.LocalDateTime;


public interface DrugChangeLogService {
    /**
     * 记录药品逻辑恢复操作
     */
    void logDrugRestoration(Drug drug, String reason);
    /**
     * 记录药品新增操作
     */
    void logDrugCreation(Drug drug);

    /**
     * 记录药品逻辑删除操作
     */
    void logDrugLogicalDeletion(Drug drug, String reason);

    /**
     * 记录药品物理删除操作
     */
    void logDrugPhysicalDeletion(Drug drug, String reason);

    /**
     * 记录药品信息变更操作
     */
    void logDrugUpdate(Drug beforeDrug, Drug afterDrug);

    /**
     * 分页查询变动记录
     */
    IPage<DrugChangeLogDTO> pageQuery(Integer pageNum, Integer pageSize, String drugName, Byte changeType,
                                      LocalDateTime startTime, LocalDateTime endTime);

    /**
     * 根据ID获取变动详情
     */
    DrugChangeLog getChangeDetail(Long id);

    /**
     * 将Drug转为快照JSON
     */
    String convertDrugToSnapshotJson(Drug drug);

    /**
     * 从JSON还原为Drug快照对象
     */
    DrugSnapshotVO parseSnapshotFromJson(String json);
}