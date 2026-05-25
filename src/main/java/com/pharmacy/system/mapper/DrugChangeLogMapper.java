package com.pharmacy.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pharmacy.system.entity.DrugBatch;
import com.pharmacy.system.entity.DrugChangeLog;
import com.pharmacy.system.entity.InventoryCheck;
import com.pharmacy.system.entity.dto.DrugChangeLogDTO;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;

public interface DrugChangeLogMapper extends BaseMapper<DrugChangeLog> {

    IPage<DrugChangeLogDTO> pageQuery(Page<DrugChangeLogDTO> page,
                                      @Param("drugName") String drugName,
                                      @Param("changeType") Byte changeType,
                                      @Param("startTime") LocalDateTime startTime,
                                      @Param("endTime") LocalDateTime endTime);
    int insertSelective(DrugChangeLog record);
    int updateByPrimaryKeySelective(DrugChangeLog record);
}
