package com.pharmacy.system.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.pharmacy.system.entity.Patient;
import com.pharmacy.system.entity.query.PatientQuery;
import com.baomidou.mybatisplus.core.metadata.IPage;

public interface PatientService extends IService<Patient> {

    /**
     * 分页查询患者
     */
    IPage<Patient> pageQuery(PatientQuery query);

    /**
     * 新增患者（带校验）
     */
    boolean addPatient(Patient patient);

    /**
     * 更新患者信息（带校验）
     */
    boolean updatePatient(Patient patient);
}