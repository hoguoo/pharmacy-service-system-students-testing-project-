package com.pharmacy.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.pharmacy.system.common.BusinessException;
import com.pharmacy.system.entity.Patient;
import com.pharmacy.system.entity.query.PatientQuery;
import com.pharmacy.system.mapper.PatientMapper;
import com.pharmacy.system.service.PatientService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Slf4j
@Service
public class PatientServiceImpl extends ServiceImpl<PatientMapper, Patient> implements PatientService {

    @Override
    public IPage<Patient> pageQuery(PatientQuery query) {
        Page<Patient> page = new Page<>(query.getPageNum(), query.getPageSize());
        LambdaQueryWrapper<Patient> wrapper = new LambdaQueryWrapper<>();

        if (StringUtils.hasText(query.getName())) {
            wrapper.like(Patient::getName, query.getName());
        }
        if (StringUtils.hasText(query.getPhone())) {
            wrapper.eq(Patient::getPhone, query.getPhone());
        }
        if (query.getGender() != null) {
            wrapper.eq(Patient::getGender, query.getGender());
        }

        wrapper.orderByDesc(Patient::getCreatedTime);
        return this.page(page, wrapper);
    }

    @Override
    public boolean addPatient(Patient patient) {
        // 校验手机号唯一性（可选）
        if (StringUtils.hasText(patient.getPhone())) {
            LambdaQueryWrapper<Patient> wrapper = new LambdaQueryWrapper<>();
            wrapper.eq(Patient::getPhone, patient.getPhone());
            if (this.count(wrapper) > 0) {
                throw new BusinessException("手机号已存在");
            }
        }
        return this.save(patient);
    }

    @Override
    public boolean updatePatient(Patient patient) {
        // 校验患者存在
        Patient exist = this.getById(patient.getId());
        if (exist == null) {
            throw new BusinessException("患者不存在");
        }
        // 手机号唯一性校验（排除自身）
        if (StringUtils.hasText(patient.getPhone())) {
            LambdaQueryWrapper<Patient> wrapper = new LambdaQueryWrapper<>();
            wrapper.eq(Patient::getPhone, patient.getPhone())
                    .ne(Patient::getId, patient.getId());
            if (this.count(wrapper) > 0) {
                throw new BusinessException("手机号已存在");
            }
        }
        return this.updateById(patient);
    }
}