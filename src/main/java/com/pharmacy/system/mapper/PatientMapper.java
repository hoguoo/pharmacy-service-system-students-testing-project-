package com.pharmacy.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pharmacy.system.entity.Patient;

/**
* @author lazhu
* @description 针对表【patient(患者信息表)】的数据库操作Mapper
* @createDate 2026-03-24 11:37:55
* @Entity generator.Patient
*/
public interface PatientMapper extends BaseMapper<Patient> {

    int deleteByPrimaryKey(Long id);

    int insert(Patient record);

    int insertSelective(Patient record);

    Patient selectByPrimaryKey(Long id);

    int updateByPrimaryKeySelective(Patient record);

    int updateByPrimaryKey(Patient record);

}
