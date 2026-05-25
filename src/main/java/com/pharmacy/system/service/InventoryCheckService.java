package com.pharmacy.system.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.pharmacy.system.entity.InventoryCheck;
import com.pharmacy.system.entity.dto.InventoryCheckCreateDTO;
import com.pharmacy.system.entity.dto.UpdateCheckDetailDTO;
import com.pharmacy.system.entity.vo.InventoryCheckVO;

import java.util.List;

public interface InventoryCheckService extends IService<InventoryCheck> {
    InventoryCheckVO createCheck(InventoryCheckCreateDTO dto, Long operatorId, String operatorName);
    void updateCheckDetails(Long checkId, List<UpdateCheckDetailDTO> items);
    void completeCheck(Long checkId);
    void approveCheck(Long checkId);
    InventoryCheckVO getCheckDetail(Long checkId);
    IPage<InventoryCheckVO> pageQuery(Page<InventoryCheck> page, Long warehouseId, Integer status);
}