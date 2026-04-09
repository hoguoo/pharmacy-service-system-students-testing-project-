package com.pharmacy.system.service.impl;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.pharmacy.system.common.utils.SecurityUtil;
import  com.pharmacy.system.mapper.DrugBatchMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.pharmacy.system.common.BusinessException;
import com.pharmacy.system.common.utils.ExpiryWarningUtil;
import com.pharmacy.system.common.utils.TraceCodeGenerator;
import com.pharmacy.system.entity.*;
import com.pharmacy.system.entity.dto.DrugBatchDTO;
import com.pharmacy.system.entity.query.DrugBatchQuery;
import com.pharmacy.system.entity.request.BatchCreateRequest;
import com.pharmacy.system.entity.request.BatchUpdateRequest;
import com.pharmacy.system.mapper.*;
import com.pharmacy.system.service.DrugBatchService;
import com.pharmacy.system.service.DrugWarningService;
import com.pharmacy.system.service.WarehouseService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.validator.internal.util.stereotypes.Lazy;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.*;
import org.springframework.util.CollectionUtils;
import java.time.temporal.ChronoUnit;
import java.util.stream.Collectors;
import java.time.format.DateTimeFormatter;
// 在类文件顶部添加导入
import org.apache.commons.lang3.StringUtils;
@Service
@Slf4j
public class DrugBatchServiceImpl extends ServiceImpl<DrugBatchMapper, DrugBatch> implements DrugBatchService {



    @Resource
    private DrugMapper drugMapper;
    @Resource
    private DrugWarningMapper drugWarningMapper;
    @Resource
    private WarehouseMapper warehouseMapper;
    @Resource
    private InventoryMovementMapper inventoryMovementMapper;
    @Resource
    private DrugBatchMapper drugBatchMapper;
    @Resource
    private TraceCodeGenerator traceCodeGenerator;
    @Resource
    private ExpiryWarningUtil expiryWarningUtil;
    @Resource
    private DrugWarningService drugWarningService; // 新增注入
    @Resource
    private WarehouseDrugStockMapper warehouseDrugStockMapper;
    @Lazy
    @Autowired
    private WarehouseService warehouseService;; // 用于同步仓库库存
    @Resource
    private PrescriptionMapper prescriptionMapper;
    @Override
    @Transactional(rollbackFor = Exception.class)
    public DrugBatch createBatch(BatchCreateRequest request) {
        log.info("创建药品批次，请求参数: {}", request);
        try {
            // 获取当前登录用户ID和用户名
            Long currentUserId = SecurityUtil.getCurrentUserId();
            String currentUsername = SecurityUtil.getCurrentUsername();
            log.info("当前操作人: {}, 用户ID: {}", currentUsername, currentUserId);

        // 1. 校验药品是否存在
        Drug drug = drugMapper.selectById(request.getDrugId());
        if (drug == null || drug.getIsDeleted() == 1) {
            throw new BusinessException(404, "药品不存在或已删除");
        }
        String batchNumber = generateBatchNumber();
        request.setBatchNumber(batchNumber);
        // 2. 校验仓库是否存在
        LambdaQueryWrapper<Warehouse> warehouseWrapper = new LambdaQueryWrapper<>();
        warehouseWrapper.eq(Warehouse::getId, request.getWarehouseId())
                .eq(Warehouse::getIsDeleted, 0);
        Warehouse warehouse = warehouseMapper.selectOne(warehouseWrapper);
        if (warehouse == null) {
            log.warn("仓库不存在或已删除，仓库ID: {}", request.getWarehouseId());
            throw new BusinessException(404, "仓库不存在或已删除");
        }

        // 3. 校验批次号是否重复
        if (isBatchNumberExists(request.getBatchNumber())) {
            log.warn("批次号已存在: {}", request.getBatchNumber());
            throw new BusinessException(400, "批次号已存在: " + request.getBatchNumber());
        }

        // 4. 校验有效期
        if (request.getExpiryDate().isBefore(request.getManufactureDate())) {
            log.warn("有效期至不能早于生产日期，有效期: {}，生产日期: {}",
                    request.getExpiryDate(), request.getManufactureDate());
            throw new BusinessException(400, "有效期至不能早于生产日期");
        }

        if (request.getExpiryDate().isBefore(LocalDate.now())) {
            log.warn("有效期至不能是过去日期，有效期: {}", request.getExpiryDate());
            throw new BusinessException(400, "有效期至不能是过去日期");
        }

        // 5. 创建批次记录
        DrugBatch drugBatch = new DrugBatch();
        BeanUtils.copyProperties(request, drugBatch);

        // 手动设置创建时间和更新时间
        //LocalDateTime now = LocalDateTime.now();
        //drugBatch.setCreateTime(now);
        //drugBatch.setUpdatedTime(now);

        // 设置默认值 - 根据实际类型选择
            //if (currentUserId != null) {
                //drugBatch.setCreatedBy(currentUserId.toString());  // 假设字段类型是String
                //drugBatch.setUpdatedBy(currentUserId.toString());
            //}


            drugBatch.setIsDeleted(0);      // 如果实体类是 Integer 类型

        drugBatch.setStockQuantity(request.getQuantity());
        drugBatch.setStatus((byte) 1);

        // 生成追溯码前缀
        if (drugBatch.getTraceCodePrefix() == null || drugBatch.getTraceCodePrefix().trim().isEmpty()) {
            String prefix = "BATC" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmm"));
            drugBatch.setTraceCodePrefix(prefix);
        }

        // 6. 保存批次
        boolean saveSuccess = save(drugBatch);
        if (!saveSuccess) {
            throw new BusinessException(500, "创建批次失败");
        }

// 7. 更新药品总库存
        int newTotalStock = drug.getStockQuantity() + request.getQuantity();
        drug.setStockQuantity(newTotalStock);
        drug.setWarehouseId(request.getWarehouseId());

// 8. 更新药品的当前批次和效期
        if (drug.getCurrentBatchId() == null ||
                drug.getExpiryDate() == null ||
                drug.getExpiryDate().isAfter(request.getExpiryDate())) {
            drug.setCurrentBatchId(drugBatch.getId());
            drug.setExpiryDate(request.getExpiryDate());
        }

// 必须设置更新时间，否则乐观锁可能失败
        //drug.setUpdateTime(LocalDateTime.now());

// 重要：重新查询一次药品，确保version是最新的
        Drug freshDrug = drugMapper.selectById(drug.getId());
        if (freshDrug != null) {
            // 将修改的字段设置到freshDrug上
            freshDrug.setStockQuantity(newTotalStock);
            freshDrug.setWarehouseId(request.getWarehouseId());
            //freshDrug.setUpdateTime(LocalDateTime.now());

            if (drug.getCurrentBatchId() == null ||
                    drug.getExpiryDate() == null ||
                    drug.getExpiryDate().isAfter(request.getExpiryDate())) {
                freshDrug.setCurrentBatchId(drugBatch.getId());
                freshDrug.setExpiryDate(request.getExpiryDate());
            }

            // 使用freshDrug进行更新，它包含最新的version
            drugMapper.updateById(freshDrug);
        }
        // 9. 记录库存变动
        recordInventoryMovement(drugBatch, "IN", request.getQuantity(), "批次入库",null, null, null);
            if (warehouseService != null) {
                try {
                    // 直接调用仓库同步方法
                    warehouseService.adjustStockFromBatchChange(
                            drugBatch.getWarehouseId(),
                            drugBatch.getDrugId(),
                            drugBatch.getId(),
                            request.getQuantity()  // 注意：这里是入库数量
                    );
                    log.info("【仓库同步】创建批次时同步仓库库存，批次ID: {}, 数量: {}",
                            drugBatch.getId(), request.getQuantity());
                } catch (Exception e) {
                    log.error("【仓库同步失败】创建批次时同步仓库库存失败，批次ID: {}, 错误: {}",
                            drugBatch.getId(), e.getMessage());
                    // 注意：这里不能抛出异常，否则会影响主业务流程
                }
            }
// ========== 新增：库存预警检查 ==========
            try {
                // 重新查询最新的药品信息（确保包含更新后的库存）
                Drug latestDrug = drugMapper.selectById(request.getDrugId());
                if (latestDrug != null) {
                    // 计算入库前的旧库存（新批次入库前，药品总库存减去本批次数量）
                    Integer oldTotalStock = latestDrug.getStockQuantity() - request.getQuantity();
                    // 1. 药品总库存预警（原有逻辑）
                    drugWarningService.checkInventoryWarning(latestDrug, oldTotalStock, latestDrug.getStockQuantity());

                    // 2. 仓库级低库存预警（新增）
                    // 对于新批次，该仓库该药品的旧库存需要从仓库库存表中查询
                    WarehouseDrugStock stock = warehouseDrugStockMapper.selectOne(
                            new LambdaQueryWrapper<WarehouseDrugStock>()
                                    .eq(WarehouseDrugStock::getWarehouseId, request.getWarehouseId())
                                    .eq(WarehouseDrugStock::getDrugId, request.getDrugId())
                    );
                    if (stock != null) {
                        Integer oldWarehouseStock = stock.getStockQuantity() - request.getQuantity(); // 入库前的仓库库存
                        Integer newWarehouseStock = stock.getStockQuantity();                         // 入库后的仓库库存
                        drugWarningService.checkWarehouseLowStock(latestDrug, request.getWarehouseId(), oldWarehouseStock, newWarehouseStock);
                    }
                }
            } catch (Exception e) {
                log.error("创建批次库存预警检查失败，药品ID: {}, 错误: {}", request.getDrugId(), e.getMessage());
            }
// ========== 预警检查结束 ==========
        log.info("创建批次成功，批次ID: {}, 批次号: {}, 操作人: {}", drugBatch.getId(), drugBatch.getBatchNumber(), currentUsername);
        return drugBatch;
        } catch (BusinessException e) {
            // 业务异常直接抛出，会被GlobalExceptionHandler处理
            log.warn("创建药品批次业务异常: {}", e.getMessage());
            throw e;
        } catch (Exception e) {
            // 捕获所有未处理的异常，转换为业务异常
            log.error("创建药品批次未知异常，请求参数: {}", request, e);
            throw new BusinessException(500, "创建药品批次失败: " + e.getMessage());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateBatch(Long batchId, BatchUpdateRequest request) {
        log.info("更新批次信息，批次ID: {}, 请求参数: {}", batchId, request);

        try {
            DrugBatch existBatch = getById(batchId);
            if (existBatch == null || existBatch.getIsDeleted() == 1) {
                throw new BusinessException(404, "批次不存在或已删除");
            }
            // 记录当前版本
            Integer currentVersion = existBatch.getVersion();
            Integer oldStockQuantity = existBatch.getStockQuantity();
            Integer oldQuantity = existBatch.getQuantity(); // 记录原入库数量

            // 1. 先确定新的入库数量
            Integer newQuantity = request.getQuantity() != null ?
                    request.getQuantity() : existBatch.getQuantity();

            // ========== 新增：自动计算库存调整 ==========
            Integer newStockQuantity = request.getStockQuantity();

            // 如果只更新了入库数量，没有指定库存数量，则等额调整库存
            if (request.getQuantity() != null && request.getStockQuantity() == null) {
                // 等额调整库存：库存变化量 = 新入库数量 - 原入库数量
                int quantityChange = newQuantity - oldQuantity;
                newStockQuantity = oldStockQuantity + quantityChange;

                // 确保库存不为负数
                if (newStockQuantity < 0) {
                    newStockQuantity = 0;
                }

                // 确保库存不超过入库数量
                if (newStockQuantity > newQuantity) {
                    newStockQuantity = newQuantity;
                }

                log.info("【自动库存调整】批次ID={}，入库: {}→{}，库存: {}→{}",
                        batchId, oldQuantity, newQuantity, oldStockQuantity, newStockQuantity);
            } else if (request.getStockQuantity() != null) {
                // 如果指定了库存数量，使用指定值
                newStockQuantity = request.getStockQuantity();
            } else {
                // 都没有指定，使用原库存
                newStockQuantity = oldStockQuantity;
            }
            // ========== 新增结束 ==========

            // 2. 验证库存数量
            if (newStockQuantity < 0) {
                throw new BusinessException(400, "库存数量不能为负数");
            }

            // 验证库存数量不能大于新的入库数量
            if (newStockQuantity > newQuantity) {
                throw new BusinessException(400,
                        String.format("库存数量(%d)不能大于入库数量(%d)",
                                newStockQuantity, newQuantity));
            }

            // 3. 更新字段
            DrugBatch updateBatch = new DrugBatch();
            updateBatch.setId(batchId);
            updateBatch.setVersion(currentVersion);  // 设置版本号
            if (request.getSupplier() != null) {
                updateBatch.setSupplier(request.getSupplier());
            }
            if (request.getPurchasePrice() != null) {
                updateBatch.setPurchasePrice(request.getPurchasePrice());
            }

            // 设置库存数量（无论是否指定，都使用计算出的newStockQuantity）
            updateBatch.setStockQuantity(newStockQuantity);

            if (request.getQuantity() != null) {
                updateBatch.setQuantity(request.getQuantity());
            }
            if (request.getStatus() != null) {
                updateBatch.setStatus(request.getStatus().byteValue());
            }
            if (request.getRemark() != null) {
                updateBatch.setRemark(request.getRemark());
            }
            if (request.getExpiryDate() != null) {
                updateBatch.setExpiryDate(request.getExpiryDate());
            }
            if (request.getManufactureDate() != null) {
                updateBatch.setManufactureDate(request.getManufactureDate());
            }

            //updateBatch.setUpdatedTime(LocalDateTime.now());

            boolean updateSuccess = updateById(updateBatch);
            if (!updateSuccess) {
                // 重新查询数据，检查是否因为版本冲突导致的失败
                DrugBatch freshBatch = getById(batchId);
                if (freshBatch != null && !freshBatch.getVersion().equals(currentVersion)) {
                    throw new BusinessException(400, "数据已被其他用户修改，请刷新后重试");
                } else {
                    throw new BusinessException(500, "更新批次失败");
                }
            }
            // ========== 新增：如果更新了库存数量，记录库存变动 ==========
            if (updateSuccess && (request.getQuantity() != null || request.getStockQuantity() != null)) {
                try {
                    // 计算库存变动量
                    int stockChange = newStockQuantity - oldStockQuantity;

                    if (stockChange != 0) {
                        String movementType = stockChange > 0 ? "IN" : "OUT";
                        String reason = "批次信息更新";
                        String remark = String.format("批次[%s]入库: %d→%d，库存: %d→%d，变动量: %d",
                                existBatch.getBatchNumber(), oldQuantity, newQuantity,
                                oldStockQuantity, newStockQuantity, stockChange);

                        // 获取更新后的批次信息
                        DrugBatch updatedBatch = getById(batchId);

                        // 记录库存变动
                        recordInventoryMovement(
                                updatedBatch,
                                movementType,
                                Math.abs(stockChange),
                                remark,
                                null, // 处方号（批次信息更新没有处方号）
                                null,
                                reason
                        );

                        log.info("【记录库存变动】批次ID: {}, 变动量: {}, 类型: {}",
                                batchId, stockChange, movementType);

                        // 更新药品总库存
                        if (updatedBatch != null) {
                            updateDrugTotalStock(updatedBatch.getDrugId(), stockChange);
                        }
                    } else if (request.getQuantity() != null) {
                        // 即使库存没变，但入库数量变了，也记录日志
                        log.info("【入库数量修正】批次ID: {}，入库数量从{}修正为{}，库存保持不变: {}",
                                batchId, oldQuantity, newQuantity, oldStockQuantity);
                    }
                } catch (Exception e) {
                    log.error("【记录库存变动异常】批次ID: {}, 错误: {}", batchId, e.getMessage());
                    // 记录失败不影响主业务，继续执行
                }
            }

            // ========== 新增：如果更新了库存数量，进行预警检查 ==========
            if (updateSuccess && (request.getQuantity() != null || request.getStockQuantity() != null)) {
                try {
                    DrugBatch batch = getById(batchId);
                    if (batch != null) {
                        Drug drug = drugMapper.selectById(batch.getDrugId());
                        if (drug != null) {
                            // 重新查询最新的库存
                            drug = drugMapper.selectById(batch.getDrugId());
                            if (drug != null) {
                                // 获取原批次库存
                                DrugBatch oldBatch = getById(batchId);
                                if (oldBatch != null) {
                                    // 计算药品库存变化
                                    Integer stockChange = newStockQuantity - oldBatch.getStockQuantity();
                                    if (stockChange != 0) {
                                        // 计算旧库存
                                        Integer oldDrugStock = drug.getStockQuantity() - stockChange;
                                        // 1. 药品总库存预警
                                        drugWarningService.checkInventoryWarning(drug, oldDrugStock, drug.getStockQuantity());
                                        // 2. 仓库级低库存预警（批次库存变动）
                                        drugWarningService.checkWarehouseLowStock(drug, batch.getWarehouseId(), oldBatch.getStockQuantity(), newStockQuantity);
                                    }
                                    DrugBatch updatedBatch = getById(batchId);
                                    if (updatedBatch != null && request.getExpiryDate() != null && !request.getExpiryDate().equals(updatedBatch.getExpiryDate())) {
                                        drugWarningService.checkBatchExpiryWarning(batchId);
                                    }
                                }
                            }
                        }
                    }
                } catch (Exception e) {
                    log.error("更新批次库存预警检查失败，批次ID: {}, 错误: {}", batchId, e.getMessage());
                }
            }
            // ========== 预警检查结束 ==========

            log.info("更新批次结果: {}", updateSuccess);
            return updateSuccess;

        } catch (BusinessException e) {
            log.warn("更新批次业务异常，批次ID: {}，错误信息: {}", batchId, e.getMessage());
            throw e;
        } catch (Exception e) {
            log.error("更新批次未知异常，批次ID: {}, 请求参数: {}", batchId, request, e);
            throw new BusinessException(500, "更新批次失败: " + e.getMessage());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteBatch(Long batchId) {
        log.info("删除批次，批次ID: {}", batchId);

        try {
            DrugBatch batch = getById(batchId);
            if (batch == null) {
                throw new BusinessException(404, "批次不存在");
            }

            // 检查批次库存
            if (batch.getStockQuantity() > 0) {
                throw new BusinessException(400, "批次还有库存，不能删除");
            }

            // 使用逻辑删除
            boolean deleteSuccess = removeById(batchId);

            // 如果删除的是当前批次，更新药品信息
            if (deleteSuccess) {
                Drug drug = drugMapper.selectById(batch.getDrugId());
                if (drug != null && drug.getCurrentBatchId() != null &&
                        drug.getCurrentBatchId().equals(batchId)) {
                    // 查找下一个批次
                    DrugBatch nextBatch = findNextBatch(batch.getDrugId());
                    if (nextBatch != null) {
                        drug.setCurrentBatchId(nextBatch.getId());
                        drug.setExpiryDate(nextBatch.getExpiryDate());
                    } else {
                        drug.setCurrentBatchId(null);
                        drug.setExpiryDate(null);
                    }
                    drugMapper.updateById(drug);
                }
            }

            log.info("删除批次结果: {}", deleteSuccess);
            return deleteSuccess;

        } catch (BusinessException e) {
            // 业务异常直接抛出
            log.warn("删除批次业务异常，批次ID: {}，错误信息: {}", batchId, e.getMessage());
            throw e;
        } catch (Exception e) {
            // 捕获所有未处理的异常
            log.error("删除批次未知异常，批次ID: {}", batchId, e);
            throw new BusinessException(500, "删除批次失败: " + e.getMessage());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DrugBatchDTO getBatchById(Long batchId) {
        try {
            DrugBatch batch = getById(batchId);
            if (batch == null || batch.getIsDeleted() == 1) {
                throw new BusinessException(404, "批次不存在或已删除");
            }

            return convertToDTO(batch);

        } catch (BusinessException e) {
            // 业务异常直接抛出
            log.warn("获取批次详情业务异常，批次ID: {}，错误信息: {}", batchId, e.getMessage());
            throw e;
        } catch (Exception e) {
            // 捕获所有未处理的异常
            log.error("获取批次详情未知异常，批次ID: {}", batchId, e);
            throw new BusinessException(500, "获取批次详情失败: " + e.getMessage());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public IPage<DrugBatchDTO> pageQuery(DrugBatchQuery query) {
        log.info("分页查询批次列表，查询参数: {}", query);

        try {
            // 参数校验
            if (query == null) {
                throw new BusinessException(400, "查询参数不能为空");
            }

            // 设置分页参数默认值
            Integer pageNum = Optional.ofNullable(query.getPageNum())
                    .filter(num -> num > 0)
                    .orElse(1);

            Integer pageSize = Optional.ofNullable(query.getPageSize())
                    .filter(size -> size > 0)
                    .filter(size -> size <= 100) // 限制最大100条
                    .orElse(10);

            query.setPageNum(pageNum);
            query.setPageSize(pageSize);

            Page<DrugBatch> page = new Page<>(query.getPageNum(), query.getPageSize());
            LambdaQueryWrapper<DrugBatch> wrapper = new LambdaQueryWrapper<>();

            // 基础条件：未删除
            wrapper.eq(DrugBatch::getIsDeleted, 0);

            // 筛选条件
            if (query.getBatchNumber() != null && !query.getBatchNumber().isEmpty()) {
                wrapper.like(DrugBatch::getBatchNumber, query.getBatchNumber());
            }
            if (StringUtils.isNotBlank(query.getDrugName())) {
                wrapper.inSql(DrugBatch::getDrugId,
                        "SELECT id FROM drug WHERE deleted = 0 AND name LIKE '%" + query.getDrugName() + "%'");
            }

            if (StringUtils.isNotBlank(query.getDrugCode())) {
                wrapper.inSql(DrugBatch::getDrugId,
                        "SELECT id FROM drug WHERE deleted = 0 AND drug_code LIKE '%" + query.getDrugCode() + "%'");
            }
            if (query.getSupplier() != null && !query.getSupplier().isEmpty()) {
                wrapper.like(DrugBatch::getSupplier, query.getSupplier());
            }
            if (query.getStatus() != null) {
                wrapper.eq(DrugBatch::getStatus, query.getStatus());
            }

            // 效期筛选
            if (query.getStartExpiryDate() != null) {
                wrapper.ge(DrugBatch::getExpiryDate, query.getStartExpiryDate());
            }
            if (query.getEndExpiryDate() != null) {
                wrapper.le(DrugBatch::getExpiryDate, query.getEndExpiryDate());
            }
            // ========== 新增：药品ID精确匹配 ==========
            if (query.getDrugId() != null) {
                wrapper.eq(DrugBatch::getDrugId, query.getDrugId());
            }
// 仓库ID筛选（新增）
            if (query.getWarehouseId() != null) {
                wrapper.eq(DrugBatch::getWarehouseId, query.getWarehouseId());
            }
            // 预警级别筛选
            if (query.getWarningLevel() != null) {
                LocalDate warningDate;
                switch (query.getWarningLevel()) {
                    case 1 -> { // 近效期（90天内）
                        warningDate = LocalDate.now().plusDays(90);
                        wrapper.le(DrugBatch::getExpiryDate, warningDate)
                                .ge(DrugBatch::getExpiryDate, LocalDate.now());
                    }
                    case 2 -> { // 危险（30天内）
                        warningDate = LocalDate.now().plusDays(30);
                        wrapper.le(DrugBatch::getExpiryDate, warningDate)
                                .ge(DrugBatch::getExpiryDate, LocalDate.now());
                    }
                    case 3 -> // 已过期
                            wrapper.lt(DrugBatch::getExpiryDate, LocalDate.now());
                }
            }

            // 排序
            if ("expiry_date".equals(query.getOrderBy())) {
                if ("asc".equalsIgnoreCase(query.getOrderType())) {
                    wrapper.orderByAsc(DrugBatch::getExpiryDate);
                } else {
                    wrapper.orderByDesc(DrugBatch::getExpiryDate);
                }
            } else if ("stock_quantity".equals(query.getOrderBy())) {
                if ("asc".equalsIgnoreCase(query.getOrderType())) {
                    wrapper.orderByAsc(DrugBatch::getStockQuantity);
                } else {
                    wrapper.orderByDesc(DrugBatch::getStockQuantity);
                }
            } else {
                wrapper.orderByDesc(DrugBatch::getCreateTime);
            }

            // 执行查询
            IPage<DrugBatch> batchPage = page(page, wrapper);

            // 转换为DTO
            IPage<DrugBatchDTO> dtoPage = batchPage.convert(this::convertToDTO);

            log.info("分页查询完成，总数: {}, 当前页: {}", dtoPage.getTotal(), dtoPage.getRecords().size());
            return dtoPage;

        } catch (BusinessException e) {
            log.warn("分页查询批次列表业务异常，查询参数: {}，错误信息: {}", query, e.getMessage());
            throw e;
        } catch (Exception e) {
            log.error("分页查询批次列表未知异常，查询参数: {}", query, e);
            throw new BusinessException(500, "分页查询批次列表失败: " + e.getMessage());
        }
    }

    @Override
    public List<DrugBatchDTO> listByDrugId(Long drugId) {
        log.info("查询药品批次，药品ID: {}", drugId);

        try {
            LambdaQueryWrapper<DrugBatch> wrapper = new LambdaQueryWrapper<>();
            wrapper.eq(DrugBatch::getDrugId, drugId)
                    .eq(DrugBatch::getIsDeleted, 0)
                    .in(DrugBatch::getStatus, Arrays.asList((byte)1, (byte)2, (byte)3))
                    .orderByAsc(DrugBatch::getExpiryDate);

            List<DrugBatch> batches = this.list(wrapper);

            // 转换为DTO列表，并根据状态决定信息详细程度
            return batches.stream()
                    .map(batch -> {
                        DrugBatchDTO dto = convertToDTO(batch);

                        // 如果状态是已出库(2)或已报损(3)，清除非必要字段
                        if (batch.getStatus() != null && (batch.getStatus() == 2 || batch.getStatus() == 3)) {
                            // 保留基本信息
                            Long id = dto.getId();
                            String batchNumber = dto.getBatchNumber();
                            Integer status = dto.getStatus();
                            String statusDesc = dto.getStatusDesc();
                            String remark = dto.getRemark();

                            // 创建新的简化DTO
                            DrugBatchDTO simpleDto = new DrugBatchDTO();
                            simpleDto.setId(id);
                            simpleDto.setBatchNumber(batchNumber);
                            simpleDto.setStatus(status);
                            simpleDto.setStatusDesc(statusDesc);

                            // 设置简化信息的备注
                            String statusText = batch.getStatus() == 2 ? "已出库" : "已报损";
                            simpleDto.setRemark("批次" + batchNumber + "状态为" + statusText);

                            return simpleDto;
                        }

                        return dto;
                    })
                    .collect(Collectors.toList());

        } catch (BusinessException e) {
            log.warn("查询药品批次业务异常，药品ID: {}，错误信息: {}", drugId, e.getMessage());
            throw e;
        } catch (Exception e) {
            log.error("查询药品批次未知异常，药品ID: {}", drugId, e);
            throw new BusinessException(500, "查询药品批次失败: " + e.getMessage());
        }
    }

    @Override
    public List<DrugBatchDTO> listExpiringBatches(int warningDays) {
        log.info("查询近效期批次，天数: {}天", warningDays);

        try {
            LocalDate now = LocalDate.now();
            LocalDate warningDate = now.plusDays(warningDays);

            LambdaQueryWrapper<DrugBatch> wrapper = new LambdaQueryWrapper<>();
            wrapper.ge(DrugBatch::getExpiryDate, now)
                    .le(DrugBatch::getExpiryDate, warningDate)
                    .eq(DrugBatch::getIsDeleted, 0)
                    .orderByAsc(DrugBatch::getExpiryDate);

            List<DrugBatch> batches = this.list(wrapper);
            return batches.stream().map(this::convertToDTO).collect(Collectors.toList());

        } catch (BusinessException e) {
            log.warn("查询近效期批次业务异常，天数: {}，错误信息: {}", warningDays, e.getMessage());
            throw e;
        } catch (Exception e) {
            log.error("查询近效期批次未知异常，天数: {}", warningDays, e);
            throw new BusinessException(500, "查询近效期批次失败: " + e.getMessage());
        }
    }

    @Override
    public List<DrugBatchDTO> listExpiredBatches() {
        log.info("查询已过期批次");

        try {
            LambdaQueryWrapper<DrugBatch> wrapper = new LambdaQueryWrapper<>();
            wrapper.lt(DrugBatch::getExpiryDate, LocalDate.now())
                    .eq(DrugBatch::getIsDeleted, 0)
                    .orderByAsc(DrugBatch::getExpiryDate);

            List<DrugBatch> batches = this.list(wrapper);
            return batches.stream().map(this::convertToDTO).collect(Collectors.toList());

        } catch (BusinessException e) {
            log.warn("查询已过期批次业务异常，错误信息: {}", e.getMessage());
            throw e;
        } catch (Exception e) {
            log.error("查询已过期批次未知异常", e);
            throw new BusinessException(500, "查询已过期批次失败: " + e.getMessage());
        }
    }

    @Override
    public List<DrugBatchDTO> listLowStockBatches() {
        log.info("查询库存不足批次");

        try {
            // 使用优化的一次性数据库查询，避免N+1问题
            List<DrugBatchDTO> batches = drugBatchMapper.selectLowStockBatchesWithDetails();

            if (CollectionUtils.isEmpty(batches)) {
                log.info("未查询到库存不足的批次");
                return Collections.emptyList();
            }

            log.info("查询到 {} 个库存不足批次", batches.size());

            // 处理预警信息
            return processBatchWarnings(batches);

        } catch (BusinessException e) {
            log.warn("查询库存不足批次业务异常，错误信息: {}", e.getMessage());
            throw e;
        } catch (Exception e) {
            log.error("查询库存不足批次未知异常", e);
            throw new BusinessException(500, "查询库存不足批次失败: " + e.getMessage());
        }
    }

    /**
     * 处理批次预警信息
     */
    private List<DrugBatchDTO> processBatchWarnings(List<DrugBatchDTO> batches) {
        return batches.stream()
                .peek(dto -> {
                    // 设置状态描述
                    setStatusDesc(dto);

                    // 计算过期预警
                    calculateExpiryWarning(dto);

                    // 计算库存不足预警级别（主要预警）
                    calculateStockWarningLevel(dto);
                })
                .collect(Collectors.toList());
    }

    /**
     * 设置状态描述
     */
    private void setStatusDesc(DrugBatchDTO dto) {
        if (dto.getStatus() != null) {
            switch (dto.getStatus()) {
                case 1:
                    dto.setStatusDesc("在库");
                    break;
                case 2:
                    dto.setStatusDesc("已出库");
                    break;
                case 3:
                    dto.setStatusDesc("已报损");
                    break;
                default:
                    dto.setStatusDesc("未知");
            }
        }
    }

    /**
     * 计算过期预警
     */
    private void calculateExpiryWarning(DrugBatchDTO dto) {
        if (dto.getExpiryDate() != null) {
            try {
                LocalDate expiryDate = dto.getExpiryDate();
                LocalDate today = LocalDate.now();

                if (expiryDate.isBefore(today)) {
                    dto.setWarningDays(0);
                    dto.setWarningLevel("已过期");
                } else {
                    long daysBetween = ChronoUnit.DAYS.between(today, expiryDate);
                    dto.setWarningDays((int) daysBetween);

                    // 如果同时有库存不足预警，以库存不足为主
                    if (dto.getWarningLevel() == null || dto.getWarningLevel().contains("正常")) {
                        if (daysBetween <= 30) {
                            dto.setWarningLevel("临期");
                        } else if (daysBetween <= 90) {
                            dto.setWarningLevel("近效期");
                        }
                    }
                }
            } catch (Exception e) {
                log.warn("计算过期预警失败，批次ID: {}", dto.getId(), e);
            }
        }
    }

    /**
     * 计算库存不足预警级别
     */
    private void calculateStockWarningLevel(DrugBatchDTO dto) {
        if (dto.getSafetyStock() != null && dto.getSafetyStock() > 0
                && dto.getStockQuantity() != null) {

            int stockQuantity = dto.getStockQuantity();
            int safetyStock = dto.getSafetyStock();

            // 计算缺货程度百分比
            double shortagePercent = (1 - (double) stockQuantity / safetyStock) * 100;

            // 计算缺货数量
            int shortageQuantity = safetyStock - stockQuantity;

            // 设置库存预警级别（优先级高于过期预警）
            String warningLevel;
            if (shortagePercent >= 80) {
                warningLevel = "紧急缺货";
            } else if (shortagePercent >= 50) {
                warningLevel = "严重缺货";
            } else if (shortagePercent >= 20) {
                warningLevel = "库存不足";
            } else {
                warningLevel = "正常";
            }

            // 如果已经是库存不足预警，添加详细信息
            if (!"正常".equals(warningLevel)) {
                dto.setWarningLevel(warningLevel + "(缺" + shortageQuantity + "件)");
            } else if (dto.getWarningLevel() == null) {
                dto.setWarningLevel(warningLevel);
            }
        }
    }

    @Override
    public boolean isBatchNumberExists(String batchNumber) {
        try {
            LambdaQueryWrapper<DrugBatch> queryWrapper = new LambdaQueryWrapper<>();
            queryWrapper.eq(DrugBatch::getBatchNumber, batchNumber)
                    .eq(DrugBatch::getIsDeleted, 0);
            return this.count(queryWrapper) > 0;
        } catch (BusinessException e) {
            log.warn("检查批次号是否存在业务异常，批次号: {}，错误信息: {}", batchNumber, e.getMessage());
            throw e;
        } catch (Exception e) {
            log.error("检查批次号是否存在未知异常，批次号: {}", batchNumber, e);
            throw new BusinessException(500, "检查批次号是否存在失败: " + e.getMessage());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateBatchStock(Long batchId, Integer quantityChange,String prescriptionNo,String transferNo, String reason) {

        log.info("更新批次库存，批次ID: {}, 库存变化: {}, 处方号: {}, 原因: {}",
                batchId, quantityChange, prescriptionNo,reason);

        try {
            String currentUsername = SecurityUtil.getCurrentUsername();
            if (quantityChange < 0 && prescriptionNo != null && !prescriptionNo.trim().isEmpty()) {
                LambdaQueryWrapper<Prescription> wrapper = new LambdaQueryWrapper<>();
                wrapper.eq(Prescription::getPrescriptionNo, prescriptionNo);
                Prescription prescription = prescriptionMapper.selectOne(wrapper);

                if (prescription == null) {
                    throw new BusinessException(400, "处方号不存在");
                }
                if (prescription.getStatus() != 2) {
                    throw new BusinessException(400, "处方未审核通过，不能出库");
                }
            }
            DrugBatch batch = getById(batchId);
            if (batch == null || batch.getIsDeleted()== 1) {
                throw new BusinessException(404, "批次不存在或已删除");
            }
            // 记录当前版本号
            Integer currentVersion = batch.getVersion();
            int newStock = batch.getStockQuantity() + quantityChange;
            if (newStock < 0) {
                throw new BusinessException(400, "库存数量不能为负数");
            }

            if (newStock > batch.getQuantity()) {
                throw new BusinessException(400, "库存数量不能大于入库数量");
            }

            // 验证业务规则：出库时必须有处方号或原因
            if (quantityChange < 0) { // 出库操作
                // 使用 Java 自带的字符串判断
                boolean hasPrescriptionNo = prescriptionNo != null && !prescriptionNo.trim().isEmpty();
                boolean hasReason = reason != null && !reason.trim().isEmpty();

                if (!hasPrescriptionNo && !hasReason) {
                    throw new BusinessException(400, "出库操作必须填写处方号或出库原因");
                }
            }

            DrugBatch updateBatch = new DrugBatch();
            updateBatch.setId(batchId);
            updateBatch.setStockQuantity(newStock);
            //updateBatch.setUpdatedTime(LocalDateTime.now());
            updateBatch.setVersion(currentVersion);
            // 如果库存为0，更新状态为已出库
            if (newStock == 0) {
                updateBatch.setStatus((byte) 2); // 已出库
            }

            boolean updateSuccess = updateById(updateBatch);
            if (!updateSuccess) {
                // 重新查询数据，检查是否因为版本冲突导致的失败
                DrugBatch freshBatch = getById(batchId);
                if (freshBatch != null && !freshBatch.getVersion().equals(currentVersion)) {
                    throw new BusinessException(400, "数据已被其他用户修改，请刷新后重试");
                } else {
                    throw new BusinessException(500, "更新批次库存失败");
                }
            }
            // 记录库存变动
            if (updateSuccess) {
                String movementType = quantityChange > 0 ? "IN" : "OUT";
                String remark = quantityChange > 0 ? "库存增加" : "库存减少";

                recordInventoryMovement(batch, movementType, Math.abs(quantityChange), remark, prescriptionNo,transferNo,reason);

                // 更新药品总库存
                updateDrugTotalStock(batch.getDrugId(), quantityChange);
                try {
                    // 获取批次信息
                    DrugBatch currentBatch = getById(batchId);

                    if (currentBatch != null && currentBatch.getWarehouseId() != null) {
                        // 调用仓库模块的库存同步方法
                        warehouseService.adjustStockFromBatchChange(
                                currentBatch.getWarehouseId(),
                                currentBatch.getDrugId(),
                                batchId,
                                quantityChange
                        );

                        log.info("【仓库库存同步】批次ID: {}, 变动量: {}, 已同步到仓库",
                                batchId, quantityChange);
                    }
                } catch (Exception e) {
                    log.error("【仓库同步失败】批次ID: {}, 错误: {}", batchId, e.getMessage());
                    // 注意：这里不能抛出异常，否则会影响主业务流程
                }
                try {
                    Drug drug = drugMapper.selectById(batch.getDrugId());
                    if (drug != null) {
                        // 重新查询最新的库存（因为刚刚更新过）
                        drug = drugMapper.selectById(batch.getDrugId());
                        if (drug != null) {
                            // 计算旧库存
                            Integer oldStock = drug.getStockQuantity() - quantityChange;
                            // 1. 药品总库存预警
                            drugWarningService.checkInventoryWarning(drug, oldStock, drug.getStockQuantity());
                            // 2. 仓库级低库存预警（批次库存变动）
                            Integer oldBatchStock = batch.getStockQuantity(); // 变动前的批次库存
                            Integer newBatchStock = newStock;                 // 变动后的批次库存
                            drugWarningService.checkWarehouseLowStock(drug, batch.getWarehouseId(), oldBatchStock, newBatchStock);
                            drugWarningService.checkBatchExpiryWarning(drug.getId());
                        }
                    }
                } catch (Exception e) {
                    log.error("库存预警检查失败，批次ID: {}, 错误: {}", batchId, e.getMessage());
                }
                // ========== 预警检查结束 ==========
            }

            log.info("更新批次库存结果: {}", updateSuccess);
            return updateSuccess;

        } catch (BusinessException e) {
            log.warn("更新批次库存业务异常，批次ID: {}，错误信息: {}", batchId, e.getMessage());
            throw e;
        } catch (Exception e) {
            log.error("更新批次库存未知异常，批次ID: {}", batchId, e);
            throw new BusinessException(500, "更新批次库存失败: " + e.getMessage());
        }
    }

    @Override
    public DrugBatchDTO getBatchStock(Long batchId) {
        try {
            DrugBatch batch = getById(batchId);
            if (batch == null || batch.getIsDeleted() == 1) {
                throw new BusinessException(404, "批次不存在或已删除");
            }
            return convertToDTO(batch);
        } catch (BusinessException e) {
            log.warn("获取批次库存业务异常，批次ID: {}，错误信息: {}", batchId, e.getMessage());
            throw e;
        } catch (Exception e) {
            log.error("获取批次库存未知异常，批次ID: {}", batchId, e);
            throw new BusinessException(500, "获取批次库存失败: " + e.getMessage());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean batchOutStock(Long batchId, Integer outQuantity, String prescriptionNo) {
        log.info("批次出库操作，批次ID: {}, 出库数量: {}, 处方号: {}", batchId, outQuantity, prescriptionNo);

        try {
            if (outQuantity <= 0) {
                throw new BusinessException(400, "出库数量必须大于0");
            }
            if (StringUtils.isBlank(prescriptionNo)) {
                throw new BusinessException(400, "正常出库必须填写处方号");
            }
            LambdaQueryWrapper<Prescription> prescriptionWrapper = new LambdaQueryWrapper<>();
            prescriptionWrapper.eq(Prescription::getPrescriptionNo, prescriptionNo);

            Prescription prescription = prescriptionMapper.selectOne(prescriptionWrapper);
            if (prescription == null) {
                throw new BusinessException(400, "处方号不存在");
            }

            if (prescription.getStatus() != 2) {
                throw new BusinessException(400, "处方状态不正常，不能出库");
            }
            return updateBatchStock(batchId, -outQuantity,prescriptionNo,null,null);
        } catch (BusinessException e) {
            log.warn("批次出库业务异常，批次ID: {}，错误信息: {}", batchId, e.getMessage());
            throw e;
        } catch (Exception e) {
            log.error("批次出库未知异常，批次ID: {}", batchId, e);
            throw new BusinessException(500, "批次出库失败: " + e.getMessage());
        }
    }
    @Override
    public DrugBatchDTO selectAvailableBatchForDrug(Long drugId, Long warehouseId, Integer requiredQuantity) {
        // 先查询指定仓库的批次
        List<DrugBatchDTO> warehouseBatches = this.listByDrugIdAndWarehouseId(drugId, warehouseId);

        // 如果没有仓库限制，查询所有批次
        if ((warehouseBatches == null || warehouseBatches.isEmpty()) && warehouseId == null) {
            warehouseBatches = this.listByDrugId(drugId);
        }

        if (warehouseBatches == null || warehouseBatches.isEmpty()) {
            throw new BusinessException(400, "药品ID=" + drugId + "没有可用批次");
        }

        // 按效期排序
        warehouseBatches.sort(Comparator.comparing(DrugBatchDTO::getExpiryDate));

        // 尝试找到单个批次足够的情况
        for (DrugBatchDTO batch : warehouseBatches) {
            if (batch.getStatus() == 1 && batch.getStockQuantity() >= requiredQuantity) {
                return batch;
            }
        }

        // 如果没有单个批次足够，计算多个批次的总库存
        int totalStock = warehouseBatches.stream()
                .filter(batch -> batch.getStatus() == 1)
                .mapToInt(DrugBatchDTO::getStockQuantity)
                .sum();

        if (totalStock >= requiredQuantity) {
            // 可以从多个批次扣减，这里返回第一个批次（后续需要扩展支持多个批次）
            return warehouseBatches.stream()
                    .filter(batch -> batch.getStatus() == 1 && batch.getStockQuantity() > 0)
                    .findFirst()
                    .orElseThrow(() -> new BusinessException(400, "没有可用批次"));
        } else {
            // 库存总量不足
            throw new BusinessException(400,
                    String.format("药品库存不足，需要%d，总库存%d", requiredQuantity, totalStock));
        }
    }

    /**
     * 按药品ID和仓库ID查询批次
     */
    public List<DrugBatchDTO> listByDrugIdAndWarehouseId(Long drugId, Long warehouseId) {
        LambdaQueryWrapper<DrugBatch> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(DrugBatch::getDrugId, drugId)
                .eq(DrugBatch::getIsDeleted, 0);

        if (warehouseId != null) {
            wrapper.eq(DrugBatch::getWarehouseId, warehouseId);
        }

        List<DrugBatch> batches = drugBatchMapper.selectList(wrapper);
        return batches.stream().map(this::convertToDTO).collect(Collectors.toList());
    }
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean batchDamage(Long batchId, Integer damageQuantity, String reason) {
        log.info("批次报损操作，批次ID: {}, 报损数量: {}, 原因: {}", batchId, damageQuantity, reason);

        try {
            if (damageQuantity <= 0) {
                throw new BusinessException(400, "报损数量必须大于0");
            }
            // 验证原因不能为空
            if (reason == null || reason.trim().isEmpty()) {
                throw new BusinessException(400, "报损原因不能为空");
            }

            // 更新库存（减少）
            boolean success = updateBatchStock(batchId, -damageQuantity,null,null,reason);

            if (success) {
                // 重新查询批次，获取最新的版本号
                DrugBatch freshBatch = getById(batchId);
                if (freshBatch == null) {
                    throw new BusinessException(404, "批次不存在");
                }
                // 记录报损信息
                // 只有当报损后库存为0时，才将状态改为“已报损”(3)；否则状态保持为“在库”(1)
                if (freshBatch.getStockQuantity() == 0) {
                    DrugBatch updateBatch = new DrugBatch();
                    updateBatch.setId(batchId);
                    updateBatch.setStatus((byte) 3); // 已报损
                    updateBatch.setVersion(freshBatch.getVersion());
                    boolean statusUpdateSuccess = updateById(updateBatch);
                    if (!statusUpdateSuccess) {
                        // 重新查询检查版本冲突
                        DrugBatch latestBatch = getById(batchId);
                        if (latestBatch != null && !latestBatch.getVersion().equals(freshBatch.getVersion())) {
                            throw new BusinessException(400, "更新状态失败，数据已被其他用户修改");
                        }
                        throw new BusinessException(500, "更新状态失败");
                    }
                }
                // ========== 新增：库存预警检查 ==========
                try {
                    DrugBatch batch = getById(batchId);
                    if (batch != null) {
                        Drug drug = drugMapper.selectById(batch.getDrugId());
                        if (drug != null) {
                            // 重新查询最新的库存
                            drug = drugMapper.selectById(batch.getDrugId());
                            if (drug != null) {
                                // 计算旧库存
                                Integer oldStock = drug.getStockQuantity() + damageQuantity;
                                // 1. 药品总库存预警
                                drugWarningService.checkInventoryWarning(drug, oldStock, drug.getStockQuantity());
                                // 2. 仓库级低库存预警（批次库存变动）
                                Integer oldBatchStock = batch.getStockQuantity() + damageQuantity; // 报损前的批次库存
                                Integer newBatchStock = batch.getStockQuantity();                   // 报损后的批次库存
                                drugWarningService.checkWarehouseLowStock(drug, batch.getWarehouseId(), oldBatchStock, newBatchStock);
                            }
                        }
                    }
                } catch (Exception e) {
                    log.error("报损库存预警检查失败，批次ID: {}, 错误: {}", batchId, e.getMessage());
                }
                // ========== 预警检查结束 ==========
            }

            return success;
        } catch (BusinessException e) {
            log.warn("批次报损业务异常，批次ID: {}，错误信息: {}", batchId, e.getMessage());
            throw e;
        } catch (Exception e) {
            log.error("批次报损未知异常，批次ID: {}", batchId, e);
            throw new BusinessException(500, "批次报损失败: " + e.getMessage());
        }
    }
    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> getBatchTraceInfoByTraceCode(String traceCode) {
        log.info("根据追溯码查询批次追溯信息: {}", traceCode);

        try {
            // 1. 通过追溯码前缀查询批次
            DrugBatch batch = drugBatchMapper.selectByTraceCodePrefix(traceCode);
            if (batch == null) {
                throw new BusinessException(404, "未找到追溯码对应的批次记录");
            }

            // 2. 查询批次详细信息（包含药品、仓库信息）
            Map<String, Object> batchDetails = drugBatchMapper.selectBatchWithDetails(batch.getId());

            // 3. 查询该批次的库存变动记录
            List<InventoryMovement> movements = inventoryMovementMapper.selectMovementsByBatchId(batch.getId());

            // 4. 查询库存变动汇总
            Map<String, Object> movementSummary = inventoryMovementMapper.selectMovementSummaryByBatchId(batch.getId());

            // 5. 构建返回结果
            Map<String, Object> result = new HashMap<>();
            result.put("batchInfo", batchDetails);
            result.put("currentStock", batch.getStockQuantity()); // 当前实际库存
            result.put("movementRecords", movements);
            result.put("movementSummary", movementSummary);

            log.info("成功查询到批次追溯信息，批次ID: {}, 当前库存: {}", batch.getId(), batch.getStockQuantity());
            return result;

        } catch (Exception e) {
            log.error("查询批次追溯信息失败，追溯码: {}", traceCode, e);
            throw new BusinessException(500, "查询批次追溯信息失败: " + e.getMessage());
        }
    }
    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<String> generateBatchTraceCodes(Long batchId) {
        log.info("生成批次追溯码，批次ID: {}", batchId);

        try {
            DrugBatch batch = getById(batchId);
            if (batch == null || batch.getIsDeleted() == 1) {
                throw new BusinessException(404, "批次不存在或已删除");
            }

            String traceCode = traceCodeGenerator.generateDrugTraceCode(
                    batch.getDrugId(),
                    batch.getBatchNumber(),
                    1
            );
            List<String> traceCodes = Collections.singletonList(traceCode);
            return traceCodes;
        } catch (BusinessException e) {
            log.warn("生成批次追溯码业务异常，批次ID: {}，错误信息: {}", batchId, e.getMessage());
            throw e;
        } catch (Exception e) {
            log.error("生成批次追溯码未知异常，批次ID: {}", batchId, e);
            throw new BusinessException(500, "生成批次追溯码失败: " + e.getMessage());
        }
    }

    public void refreshStockAndCreateWarning(Long drugId) {
        log.info("【开始以批次数据为主刷新药品库存】药品ID: {}", drugId);

        int totalFixed = 0;

        try {
            LambdaQueryWrapper<Drug> drugWrapper = new LambdaQueryWrapper<>();
            drugWrapper.eq(Drug::getIsDeleted, 0);
            if (drugId != null) {
                drugWrapper.eq(Drug::getId, drugId);
            }
            List<Drug> drugs = drugMapper.selectList(drugWrapper);

            if (CollectionUtils.isEmpty(drugs)) {
                log.warn("【库存刷新】未找到有效药品");
                return;
            }

            for (Drug drug : drugs) {
                try {
                    boolean fixed = refreshSingleDrugStock(drug);
                    if (fixed) {
                        totalFixed++;
                    }
                } catch (Exception e) {
                    log.error("【库存刷新异常】药品ID: {}, 名称: {}, 错误: {}",
                            drug.getId(), drug.getName(), e.getMessage(), e);
                }
            }

            log.info("【库存刷新完成】处理{}个药品，修复{}个", drugs.size(), totalFixed);

        } catch (Exception e) {
            log.error("【库存刷新】整体异常", e);
            throw new RuntimeException("库存刷新失败: " + e.getMessage(), e);
        }
    }

    /**
     * 刷新单个药品库存（以批次数据为主）
     * @return true-库存已修复，false-无变化
     */
    private boolean refreshSingleDrugStock(Drug drug) {
        // 查询所有有效批次：未删除、状态为1（正常）且未过期（排除status=4）
        LambdaQueryWrapper<DrugBatch> batchWrapper = new LambdaQueryWrapper<>();
        batchWrapper.eq(DrugBatch::getDrugId, drug.getId())
                .eq(DrugBatch::getIsDeleted, 0)
                .eq(DrugBatch::getStatus, 1);   // 只取正常批次，已过期（status=4）不参与计算

        List<DrugBatch> batches = drugBatchMapper.selectList(batchWrapper);

        // 情况1：无有效批次
        if (CollectionUtils.isEmpty(batches)) {
            if (drug.getStockQuantity() == 0) {
                // 库存已为0，无任何操作
                return false;
            }

            // 库存>0但无批次，需清零并创建预警
            int oldStock = drug.getStockQuantity();

            // 1) 标记所有未处理的类型9预警为已处理（旧预警失效）
            LambdaUpdateWrapper<DrugWarning> updateWrapper = new LambdaUpdateWrapper<>();
            updateWrapper.eq(DrugWarning::getDrugId, drug.getId())
                    .eq(DrugWarning::getWarningType, 9)
                    .eq(DrugWarning::getIsProcessed, 0)
                    .eq(DrugWarning::getIsDeleted, 0)
                    .set(DrugWarning::getIsProcessed, 1)
                    .set(DrugWarning::getProcessedTime, LocalDateTime.now())
                    .set(DrugWarning::getProcessRemark, "批次数据为空，库存已清零");
            drugWarningMapper.update(null, updateWrapper);

            // 2) 药品库存清零
            drug.setStockQuantity(0);
            drug.setUpdateTime(LocalDateTime.now());
            drugMapper.updateById(drug);

            // 3) 记录库存变动
            recordInventoryMovementWithoutBatch(drug, -oldStock, oldStock, 0);

            // 4) 插入新的类型9预警（未处理）
            DrugWarning warning = new DrugWarning();
            warning.setDrugId(drug.getId());
            warning.setWarningType((byte) 9);
            warning.setWarningMsg(String.format("【库存不一致】药品【%s(%s)】在批次表中无有效批次，库存已自动设为0",
                    drug.getName(), drug.getDrugCode()));
            warning.setIsProcessed((byte) 0);
            warning.setIsDeleted((byte) 0);
            drugWarningMapper.insert(warning);

            log.warn("【库存清零】药品ID={}, 名称={}, 原库存={}, 批次为空，已清零并生成类型9预警",
                    drug.getId(), drug.getName(), oldStock);
            return true;
        }

        // 情况2：存在有效批次，计算批次总库存
        int batchTotalStock = batches.stream()
                .mapToInt(DrugBatch::getStockQuantity)
                .sum();

        boolean stockChanged = false;
        boolean warehouseFixed = false;
        boolean hasOldWarning = hasExistingConsistencyWarning(drug.getId());

        // 库存不一致
        if (drug.getStockQuantity() != batchTotalStock) {
            int oldStock = drug.getStockQuantity();
            drug.setStockQuantity(batchTotalStock);
            drug.setUpdateTime(LocalDateTime.now());
            drugMapper.updateById(drug);

            // 记录库存变动
            recordInventoryMovementWithoutBatch(drug, batchTotalStock - oldStock, oldStock, batchTotalStock);
            stockChanged = true;
            log.info("【库存已修复】药品ID={}, 名称={}, 库存从{}调整为{}",
                    drug.getId(), drug.getName(), oldStock, batchTotalStock);
        }
        // ========== 修复仓库不一致 ==========
        warehouseFixed = checkAndFixWarehouse(drug, batches);
        if (warehouseFixed) {
            log.info("【仓库已修复】药品ID={}, 名称={}, 仓库已更新为主仓库",
                    drug.getId(), drug.getName());
        }
        // 若存在未处理的类型9预警（无论库存是否变更，只要现在库存与批次一致，都应标记为已处理）
        if (hasOldWarning) {
            LambdaUpdateWrapper<DrugWarning> updateWrapper = new LambdaUpdateWrapper<>();
            updateWrapper.eq(DrugWarning::getDrugId, drug.getId())
                    .eq(DrugWarning::getWarningType, 9)
                    .eq(DrugWarning::getIsProcessed, 0)
                    .eq(DrugWarning::getIsDeleted, 0)
                    .set(DrugWarning::getIsProcessed, 1)
                    .set(DrugWarning::getProcessedTime, LocalDateTime.now())
                    .set(DrugWarning::getProcessRemark, "库存已与批次同步");
            drugWarningMapper.update(null, updateWrapper);
            log.info("【预警解除】药品ID={}, 类型9预警已标记为已处理", drug.getId());
        }

        return stockChanged;
    }
    private boolean hasExistingConsistencyWarning(Long drugId) {
        LambdaQueryWrapper<DrugWarning> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(DrugWarning::getDrugId, drugId)
                .eq(DrugWarning::getWarningType, 9) // 一致性预警类型
                .eq(DrugWarning::getIsProcessed, 0)
                .eq(DrugWarning::getIsDeleted, 0);

        return drugWarningMapper.selectCount(wrapper) > 0;
    }
    /**
     * 检查并修复仓库信息
     */
    private boolean checkAndFixWarehouse(Drug drug, List<DrugBatch> batches) {
        boolean warehouseFixed = false;

        if (!CollectionUtils.isEmpty(batches)) {
            // 找出批次的主要仓库（库存最多的仓库）
            Map<Long, Integer> warehouseStockMap = new HashMap<>();
            for (DrugBatch batch : batches) {
                if (batch.getWarehouseId() != null) {
                    warehouseStockMap.merge(batch.getWarehouseId(),
                            batch.getStockQuantity(), Integer::sum);
                }
            }

            if (!warehouseStockMap.isEmpty()) {
                Map.Entry<Long, Integer> mainWarehouse = warehouseStockMap.entrySet()
                        .stream()
                        .max(Map.Entry.comparingByValue())
                        .orElse(null);

                if (mainWarehouse != null && !Objects.equals(drug.getWarehouseId(), mainWarehouse.getKey())) {
                    Long oldWarehouseId = drug.getWarehouseId();

                    drug.setWarehouseId(mainWarehouse.getKey());
                    drug.setUpdateTime(LocalDateTime.now());
                    drugMapper.updateById(drug);

                    warehouseFixed = true;

                    log.info("【仓库已修复】药品ID={}, 名称={}, 仓库从{}调整为{}",
                            drug.getId(), drug.getName(), oldWarehouseId, mainWarehouse.getKey());
                }
            }
        }

        return warehouseFixed;
    }

    /**
     * 检查是否已有库存变更预警
     */
    //private boolean hasExistingStockChangeWarning(Long drugId) {
    //    LambdaQueryWrapper<DrugWarning> wrapper = new LambdaQueryWrapper<>();
     //   wrapper.eq(DrugWarning::getDrugId, drugId)
     //           .eq(DrugWarning::getWarningType, 10) // 库存变更预警类型
     //           .eq(DrugWarning::getIsProcessed, 0)
     //           .eq(DrugWarning::getIsDeleted, 0);
//
       //  return drugWarningMapper.selectCount(wrapper) > 0;
    //}

    /**
     * 创建库存变更预警
     */
   // private void createStockChangeWarning(Drug drug) {
     //   DrugWarning warning = new DrugWarning();
    //    warning.setDrugId(drug.getId());
    //    warning.setWarningType((byte) 10); // 使用新的预警类型10表示库存变更
    //    warning.setWarningMsg(String.format("【库存已同步】药品【%s(%s)】的库存已根据批次数据自动同步",
     //           drug.getName(), drug.getDrugCode()));
     //   //warning.setWarningTime(LocalDateTime.now());
     //   warning.setIsProcessed((byte) 0);
     //   warning.setIsDeleted((byte) 0);
//
       //  drugWarningMapper.insert(warning);
//
       //  log.info("【生成库存变更预警】药品ID={}, 药品名称={}", drug.getId(), drug.getName());
    //}

// ============ 私有方法 ============

    public void recordInventoryMovement(DrugBatch batch, String movementType, Integer quantity, String remark, String prescriptionNo,String transferNo, String reason) {
        try {
            Long currentUserId = SecurityUtil.getCurrentUserId();
            String currentUsername = SecurityUtil.getCurrentUsername();
            InventoryMovement movement = new InventoryMovement();
            movement.setMovementType(movementType);
            movement.setQty(quantity);
            movement.setBatchId(batch.getId());
            movement.setToWarehouseId(batch.getWarehouseId());
            movement.setPrescriptionNo(prescriptionNo); // 设置处方号
            movement.setMovementDate(LocalDateTime.now());
            movement.setRemarks(remark);
            movement.setTransferNo(transferNo);
            movement.setOperatorId(currentUserId);      // 设置operator_id
            movement.setOperatorName(currentUsername);
            movement.setReason(reason);
            movement.setOperatorName(currentUsername);
            //movement.setUpdatedTime(LocalDateTime.now());
            // ========== 关键修改：根据变动类型设置源仓库和目标仓库 ==========
            if ("IN".equals(movementType)) {
                // 入库：目标仓库为批次所在仓库，源仓库为空
                movement.setToWarehouseId(batch.getWarehouseId());
                movement.setFromWarehouseId(null);
            } else if ("OUT".equals(movementType)) {
                // 出库：源仓库为批次所在仓库，目标仓库为空
                movement.setFromWarehouseId(batch.getWarehouseId());
                movement.setToWarehouseId(null);
            } else {
                // 其他类型（如调拨中的出库或入库），同样按上述规则处理
                movement.setFromWarehouseId(batch.getWarehouseId());
                movement.setToWarehouseId(null);
            }

            if (currentUserId != null) {
                // 假设InventoryMovement有createdBy字段，类型为String
                movement.setCreatedBy(String.valueOf(currentUserId));
            }
            inventoryMovementMapper.insert(movement);
            log.info("记录库存移动成功，批次ID: {}, 类型: {}, 数量: {}, 原因: {}, 操作人: {}",
                    batch.getId(), movementType, quantity, reason,currentUsername);
        } catch (Exception e) {
            log.error("记录库存移动失败，批次ID: {}", batch.getId(), e);
            throw new BusinessException(500, "记录库存移动失败: " + e.getMessage());
        }
    }

    /**
     * 转换为DTO（简化版，主要用于单个对象转换）
     */
    protected DrugBatchDTO convertToDTO(DrugBatch batch) {
        try {
            DrugBatchDTO dto = new DrugBatchDTO();
            BeanUtils.copyProperties(batch, dto);

            // 获取药品信息
            Drug drug = drugMapper.selectById(batch.getDrugId());
            if (drug != null) {
                dto.setDrugName(drug.getName());
                dto.setStatus(batch.getStatus().intValue());
                dto.setDrugCode(drug.getDrugCode());
                dto.setSpecification(drug.getSpecification());
                dto.setUnitPrice(drug.getUnitPrice());
                dto.setSafetyStock(drug.getSafetyStock()); // 添加安全库存
                dto.setStatus(batch.getStatus().intValue());
            }

            // 获取仓库信息
            if (batch.getWarehouseId() != null) {
                Warehouse warehouse = warehouseMapper.selectById(batch.getWarehouseId());
                if (warehouse != null && warehouse.getIsDeleted() == 0) {
                    dto.setWarehouseName(warehouse.getWarehouseName());
                    dto.setWarehouseCode(warehouse.getWarehouseCode());
                }
            }

            // 计算预警信息
            calculateBatchWarnings(dto, batch);

            return dto;
        } catch (Exception e) {
            log.error("转换批次DTO失败，批次ID: {}", batch.getId(), e);
            throw new BusinessException(500, "转换批次信息失败");
        }
    }

    /**
     * 计算批次预警信息
     */
    private void calculateBatchWarnings(DrugBatchDTO dto, DrugBatch batch) {
        // 过期预警
        if (batch.getExpiryDate() != null) {
            int daysToExpiry = expiryWarningUtil.calculateDaysToExpiry(batch.getExpiryDate());
            int warningLevel = expiryWarningUtil.getExpiryWarningLevel(batch.getExpiryDate());
            dto.setWarningDays(daysToExpiry);
            dto.setWarningLevel(expiryWarningUtil.getWarningLevelDesc(warningLevel));
        }

        // 库存不足预警（如果有安全库存信息）
        if (dto.getSafetyStock() != null && dto.getSafetyStock() > 0
                && dto.getStockQuantity() != null) {
            calculateStockWarningLevel(dto);
        }
    }
    private DrugBatchDTO selectEarliestBatch(List<DrugBatchDTO> batches, Integer requiredQuantity) {
        List<DrugBatchDTO> availableBatches = batches.stream()
                .filter(batch -> batch.getStatus() == 1) // 1-在库
                .filter(batch -> batch.getStockQuantity() >= requiredQuantity)
                .sorted(Comparator.comparing(DrugBatchDTO::getExpiryDate))
                .collect(Collectors.toList());

        if (availableBatches.isEmpty()) {
            throw new BusinessException(400,
                    String.format("药品批次库存不足，需要数量: %d", requiredQuantity));
        }

        return availableBatches.get(0);
    }
    private DrugBatch findNextBatch(Long drugId) {
        try {
            LambdaQueryWrapper<DrugBatch> wrapper = new LambdaQueryWrapper<>();
            wrapper.eq(DrugBatch::getDrugId, drugId)
                    .eq(DrugBatch::getIsDeleted, 0)
                    .eq(DrugBatch::getStatus, (byte) 1)
                    .gt(DrugBatch::getStockQuantity, 0)
                    .orderByAsc(DrugBatch::getExpiryDate)
                    .last("LIMIT 1");

            return getOne(wrapper);
        } catch (Exception e) {
            log.error("查找下一个批次失败，药品ID: {}", drugId, e);
            throw new BusinessException(500, "查找下一个批次失败");
        }
    }

    private void updateDrugTotalStock(Long drugId, Integer quantityChange) {
        try {
            Drug drug = drugMapper.selectById(drugId);
            if (drug != null) {
                int newTotalStock = drug.getStockQuantity() + quantityChange;
                drug.setStockQuantity(newTotalStock);
                drugMapper.updateById(drug);
            }
        } catch (Exception e) {
            log.error("更新药品总库存失败，药品ID: {}", drugId, e);
            throw new BusinessException(500, "更新药品总库存失败");
        }
    }
    @Override
    public long count() {
        return drugBatchMapper.selectCount(new QueryWrapper<DrugBatch>().eq("is_deleted", 0));
    }
    public void recordInventoryMovementWithoutBatch(Drug drug, Integer movementQty,
                                                     Integer oldStockQuantity, Integer newStockQuantity) {
        try {
            InventoryMovement movement = new InventoryMovement();

            // 使用更短的字符串，避免数据截断
            String movementType = movementQty > 0 ? "IN" : "OUT";

            movement.setMovementType(movementType);
            movement.setQty(Math.abs(movementQty));

            movement.setMovementDate(LocalDateTime.now());

            String remark = String.format("药品[%s](编码:%s)库存从 %d 调整到 %d，变动数量: %d",
                    drug.getName(), drug.getDrugCode(), oldStockQuantity, newStockQuantity, movementQty);
            movement.setRemarks(remark);
            movement.setReason("手动调整库存");
            movement.setUpdatedTime(LocalDateTime.now());

            inventoryMovementMapper.insert(movement);
            // ========== 新增：库存预警检查 ==========
            try {
                // 重新查询药品信息，确保是最新的
                drug = drugMapper.selectById(drug.getId());
                if (drug != null) {
                    drugWarningService.checkInventoryWarning(drug, oldStockQuantity, newStockQuantity);
                }
            } catch (Exception e) {
                log.error("无批次库存变动预警检查失败，药品ID: {}, 错误: {}", drug.getId(), e.getMessage());
            }
            // ========== 预警检查结束 ==========
            log.info("记录库存变动(无批次)成功，药品ID: {}, 变动数量: {}", drug.getId(), movementQty);
        } catch (Exception e) {
            log.error("记录库存变动(无批次)失败，药品ID: {}", drug.getId(), e);
            // 重新抛出异常，让事务回滚
            throw new BusinessException(500, "记录库存变动失败: " + e.getMessage());
        }
    }
    private String generateBatchNumber() {
        String dateStr = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        String prefix = "BATCH" + dateStr;
        // 查询当天最大序号（示例，需自行实现）
        LambdaQueryWrapper<DrugBatch> wrapper = new LambdaQueryWrapper<>();
        wrapper.likeRight(DrugBatch::getBatchNumber, prefix)
                .orderByDesc(DrugBatch::getBatchNumber)
                .last("LIMIT 1");
        DrugBatch lastBatch = drugBatchMapper.selectOne(wrapper);
        int seq = 1;
        if (lastBatch != null) {
            String lastNo = lastBatch.getBatchNumber();
            String seqStr = lastNo.substring(prefix.length());
            seq = Integer.parseInt(seqStr) + 1;
        }
        return prefix + String.format("%04d", seq);
    }
    }

