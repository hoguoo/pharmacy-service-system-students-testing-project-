package com.pharmacy.system.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pharmacy.system.common.Result;
import com.pharmacy.system.common.utils.SecurityUtil;
import com.pharmacy.system.entity.InventoryCheck;
import com.pharmacy.system.entity.dto.InventoryCheckCreateDTO;
import com.pharmacy.system.entity.dto.UpdateCheckDetailDTO;
import com.pharmacy.system.entity.vo.InventoryCheckVO;
import com.pharmacy.system.service.InventoryCheckService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/inventory-check")
@RequiredArgsConstructor
public class InventoryCheckController {

    private final InventoryCheckService inventoryCheckService;

    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST')")
    public Result<InventoryCheckVO> create(@RequestBody InventoryCheckCreateDTO dto) {
        Long operatorId = SecurityUtil.getCurrentUserId();
        String operatorName = SecurityUtil.getCurrentUsername();
        return Result.success(inventoryCheckService.createCheck(dto, operatorId, operatorName));
    }

    @GetMapping("/{id}")
    public Result<InventoryCheckVO> getDetail(@PathVariable Long id) {
        return Result.success(inventoryCheckService.getCheckDetail(id));
    }

    @PostMapping("/{id}/update-details")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST')")
    public Result<Void> updateDetails(@PathVariable Long id, @RequestBody List<UpdateCheckDetailDTO> items) {
        inventoryCheckService.updateCheckDetails(id, items);
        return Result.success();
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST')")
    public Result<Void> complete(@PathVariable Long id) {
        inventoryCheckService.completeCheck(id);
        return Result.success();
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> approve(@PathVariable Long id) {
        inventoryCheckService.approveCheck(id);
        return Result.success();
    }

    @GetMapping("/page")
    public Result<IPage<InventoryCheckVO>> page(@RequestParam(defaultValue = "1") Integer current,
                                                @RequestParam(defaultValue = "10") Integer size,
                                                Long warehouseId,
                                                Integer status) {
        Page<InventoryCheck> page = new Page<>(current, size);
        return Result.success(inventoryCheckService.pageQuery(page, warehouseId, status));
    }
}