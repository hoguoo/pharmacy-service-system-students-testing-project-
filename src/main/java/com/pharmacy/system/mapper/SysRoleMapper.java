package com.pharmacy.system.mapper;

import com.pharmacy.system.entity.SysRole;

/**
* @author lazhu
* @description 针对表【sys_role(角色表)】的数据库操作Mapper
* @createDate 2026-01-19 15:00:09
* @Entity generator.SysRole
*/
public interface SysRoleMapper {

    int deleteByPrimaryKey(Long id);

    int insert(SysRole record);

    int insertSelective(SysRole record);

    SysRole selectByPrimaryKey(Long id);

    int updateByPrimaryKeySelective(SysRole record);

    int updateByPrimaryKey(SysRole record);

}
