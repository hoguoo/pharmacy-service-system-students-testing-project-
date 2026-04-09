package com.pharmacy.system.service.impl;

import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.pharmacy.system.common.utils.SecurityUtil;
import com.pharmacy.system.entity.Drug;
import com.pharmacy.system.entity.DrugChangeLog;
import com.pharmacy.system.entity.dto.DrugChangeLogDTO;
import com.pharmacy.system.entity.vo.DrugSnapshotVO;
import com.pharmacy.system.mapper.DrugChangeLogMapper;
import com.pharmacy.system.service.DrugChangeLogService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@Slf4j
public class DrugChangeLogServiceImpl extends ServiceImpl<DrugChangeLogMapper, DrugChangeLog> implements DrugChangeLogService {

    @Resource
    private DrugChangeLogMapper drugChangeLogMapper;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW,rollbackFor = Exception.class)
    public void logDrugCreation(Drug drug) {
        DrugChangeLog changeLog = new DrugChangeLog();
        changeLog.setDrugId(drug.getId());
        changeLog.setDrugCode(drug.getDrugCode());
        changeLog.setDrugName(drug.getName());
        changeLog.setChangeType((byte) 1); // 1-新增
        changeLog.setBeforeChange(null); // 新增时无前值
        changeLog.setAfterChange(convertDrugToSnapshotJson(drug));

        // MyMetaObjectHandler会自动填充operatorId、operatorName和operationTime
        changeLog.setRemark("新增药品");

        this.save(changeLog);
        log.info("【记录药品新增】药品ID: {}, 药品名称: {}", drug.getId(), drug.getName());
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW,rollbackFor = Exception.class)
    public void logDrugLogicalDeletion(Drug drug, String reason) {
        DrugChangeLog changeLog = new DrugChangeLog();
        changeLog.setDrugId(drug.getId());
        changeLog.setDrugCode(drug.getDrugCode());
        changeLog.setDrugName(drug.getName());
        changeLog.setChangeType((byte) 4); // 4-逻辑删除

        // 逻辑删除：记录删除前的状态
        changeLog.setBeforeChange(convertDrugToSnapshotJson(drug));

        // 逻辑删除后，药品记录还在，所以可以记录删除后的状态（is_deleted=1）
        Drug afterDrug = new Drug();
        afterDrug.setId(drug.getId());
        afterDrug.setDrugCode(drug.getDrugCode());
        afterDrug.setName(drug.getName());
        afterDrug.setIsDeleted(1);
        changeLog.setAfterChange(convertDrugToSnapshotJson(afterDrug));

        changeLog.setRemark("逻辑删除药品，原因: " + (reason != null ? reason : "未知"));

        this.save(changeLog);
        log.info("【记录药品逻辑删除】药品ID: {}, 药品名称: {}, 原因: {}",
                drug.getId(), drug.getName(), reason);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW,rollbackFor = Exception.class)
    public void logDrugPhysicalDeletion(Drug drug, String reason) {
        DrugChangeLog changeLog = new DrugChangeLog();
        changeLog.setDrugId(drug.getId());
        changeLog.setDrugCode(drug.getDrugCode());
        changeLog.setDrugName(drug.getName());
        changeLog.setChangeType((byte) 2); // 2-物理删除

        // 物理删除：只记录删除前的状态
        changeLog.setBeforeChange(convertDrugToSnapshotJson(drug));
        changeLog.setAfterChange(null); // 物理删除后无值

        changeLog.setRemark("物理删除药品，原因: " + (reason != null ? reason : "未知"));

        this.save(changeLog);
        log.info("【记录药品物理删除】药品ID: {}, 药品名称: {}, 原因: {}",
                drug.getId(), drug.getName(), reason);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW,rollbackFor = Exception.class)
    public void logDrugUpdate(Drug beforeDrug, Drug afterDrug) {
        DrugChangeLog changeLog = new DrugChangeLog();
        changeLog.setDrugId(beforeDrug.getId());
        changeLog.setDrugCode(beforeDrug.getDrugCode());
        changeLog.setDrugName(beforeDrug.getName());
        changeLog.setChangeType((byte) 3); // 3-信息变更
        changeLog.setBeforeChange(convertDrugToSnapshotJson(beforeDrug));
        changeLog.setAfterChange(convertDrugToSnapshotJson(afterDrug));
        changeLog.setRemark("更新药品信息");

        this.save(changeLog);
        log.info("【记录药品更新】药品ID: {}, 药品名称: {}", beforeDrug.getId(), beforeDrug.getName());
    }

    @Override
    public IPage<DrugChangeLogDTO> pageQuery(Integer pageNum, Integer pageSize, String drugName,
                                             Byte changeType, LocalDateTime startTime, LocalDateTime endTime) {
        Page<DrugChangeLogDTO> page = new Page<>(pageNum, pageSize);
        return drugChangeLogMapper.pageQuery(page, drugName, changeType, startTime, endTime);
    }

    @Override
    public DrugChangeLog getChangeDetail(Long id) {
        LambdaQueryWrapper<DrugChangeLog> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(DrugChangeLog::getId, id);
        // 移除对 isDeleted 的查询条件
        // .eq(DrugChangeLog::getIsDeleted, 0);
        return this.getOne(wrapper);
    }
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW,rollbackFor = Exception.class)
    public void logDrugRestoration(Drug drug, String reason) {
        DrugChangeLog changeLog = new DrugChangeLog();
        changeLog.setDrugId(drug.getId());
        changeLog.setDrugCode(drug.getDrugCode());
        changeLog.setDrugName(drug.getName());
        changeLog.setChangeType((byte) 5); // 5-逻辑恢复

        // 逻辑恢复：记录恢复前的状态（is_deleted=1）
        Drug beforeDrug = new Drug();
        beforeDrug.setId(drug.getId());
        beforeDrug.setDrugCode(drug.getDrugCode());
        beforeDrug.setName(drug.getName());
        beforeDrug.setIsDeleted(1);
        changeLog.setBeforeChange(convertDrugToSnapshotJson(beforeDrug));

        // 逻辑恢复后：药品恢复，is_deleted=0
        Drug afterDrug = new Drug();
        afterDrug.setId(drug.getId());
        afterDrug.setDrugCode(drug.getDrugCode());
        afterDrug.setName(drug.getName());
        afterDrug.setIsDeleted(0);
        changeLog.setAfterChange(convertDrugToSnapshotJson(afterDrug));

        changeLog.setRemark("恢复逻辑删除的药品，原因: " + (reason != null ? reason : "未知"));

        this.save(changeLog);
        log.info("【记录药品逻辑恢复】药品ID: {}, 药品名称: {}, 原因: {}",
                drug.getId(), drug.getName(), reason);
    }

    @Override
    public String convertDrugToSnapshotJson(Drug drug) {
        DrugSnapshotVO snapshot = new DrugSnapshotVO();
        snapshot.setId(drug.getId());
        snapshot.setDrugCode(drug.getDrugCode());
        snapshot.setName(drug.getName());
        snapshot.setTradeName(drug.getTradeName());
        snapshot.setSpecification(drug.getSpecification());
        snapshot.setManufacturer(drug.getManufacturer());
        snapshot.setDrugType(drug.getDrugType());
        snapshot.setPrescriptionType(drug.getPrescriptionType());
        snapshot.setUnitPrice(drug.getUnitPrice());
        snapshot.setStockQuantity(drug.getStockQuantity());
        snapshot.setSafetyStock(drug.getSafetyStock());
        snapshot.setStatus(drug.getStatus());
        snapshot.setCreateTime(drug.getCreateTime());
        snapshot.setUpdateTime(drug.getUpdateTime());
        snapshot.setIsDeleted(drug.getIsDeleted());
        snapshot.setVersion(drug.getVersion());
        snapshot.setCurrentBatchId(drug.getCurrentBatchId());
        snapshot.setExpiryDate(drug.getExpiryDate());
        snapshot.setWarehouseId(drug.getWarehouseId());
        snapshot.setMinStock(drug.getMinStock());
        snapshot.setMaxStock(drug.getMaxStock());
        snapshot.setUnit(drug.getUnit());
        snapshot.setCreatedBy(drug.getCreatedBy());
        snapshot.setUpdatedBy(drug.getUpdatedBy());

        return JSON.toJSONString(snapshot);
    }

    @Override
    public DrugSnapshotVO parseSnapshotFromJson(String json) {
        return JSON.parseObject(json, DrugSnapshotVO.class);
    }
}