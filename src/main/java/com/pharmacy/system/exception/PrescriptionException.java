package com.pharmacy.system.exception;

import lombok.Getter;
import com.pharmacy.system.common.BusinessException;

import java.math.BigDecimal;

@Getter
public class PrescriptionException extends BusinessException {

    // 构造函数
    public PrescriptionException(Integer code, String message) {
        super(code, message);
    }

    public PrescriptionException(String message) {
        super(400, message);
    }

    // 静态工厂方法
    public static PrescriptionException notFound() {
        return new PrescriptionException(404, "处方不存在");
    }

    public static PrescriptionException notFound(Long id) {
        return new PrescriptionException(404, "处方不存在，ID: " + id);
    }

    public static PrescriptionException invalidStatus() {
        return new PrescriptionException(400, "处方状态无效");
    }

    public static PrescriptionException statusNotAllowed() {
        return new PrescriptionException(400, "当前状态不允许此操作");
    }





    public static PrescriptionException detailNotFound() {
        return new PrescriptionException(400, "处方明细不存在");
    }

    public static PrescriptionException detailNotFound(Long detailId) {
        return new PrescriptionException(400, "处方明细不存在，ID: " + detailId);
    }



    public static PrescriptionException patientInfoRequired() {
        return new PrescriptionException(400, "患者信息不能为空");
    }

    public static PrescriptionException diagnosisRequired() {
        return new PrescriptionException(400, "诊断结果不能为空");
    }

    public static PrescriptionException drugListEmpty() {
        return new PrescriptionException(400, "处方药品列表不能为空");
    }

    public static PrescriptionException auditRequired() {
        return new PrescriptionException(400, "处方需要审核");
    }

    public static PrescriptionException alreadyDispensed() {
        return new PrescriptionException(400, "处方已发药");
    }

    public static PrescriptionException alreadyCanceled() {
        return new PrescriptionException(400, "处方已作废");
    }

    public static PrescriptionException notApproved() {
        return new PrescriptionException(400, "处方未审核通过");
    }

    public static PrescriptionException createFailed(String reason) {
        return new PrescriptionException(500, "处方创建失败：" + reason);
    }

    public static PrescriptionException updateFailed(String reason) {
        return new PrescriptionException(500, "处方更新失败：" + reason);
    }

    public static PrescriptionException deleteFailed(String reason) {
        return new PrescriptionException(500, "处方删除失败：" + reason);
    }

    public static PrescriptionException queryFailed(String reason) {
        return new PrescriptionException(500, "处方查询失败：" + reason);
    }
    public static PrescriptionException invalidPrescriptionId() {
        return new PrescriptionException(400, "处方ID无效");
    }

    public static PrescriptionException invalidDrugId() {
        return new PrescriptionException(400, "药品ID无效");
    }

    public static PrescriptionException invalidQuantity() {
        return new PrescriptionException(400, "药品数量无效");
    }

    public static PrescriptionException invalidUnitPrice() {
        return new PrescriptionException(400, "药品单价无效");
    }

    public static PrescriptionException detailListEmpty() {
        return new PrescriptionException(400, "处方明细列表为空");
    }

    public static PrescriptionException detailNull() {
        return new PrescriptionException(400, "处方明细不能为空");
    }

    // 如果还没有这个方法，也添加
    public static PrescriptionException drugNotExists(Long drugId) {
        return new PrescriptionException(400, "药品不存在，ID: " + drugId);
    }

    // 添加insufficientStock方法以解决之前的编译错误
    public static PrescriptionException insufficientStock(Long drugId, BigDecimal required, Integer available) {
        String msg = String.format("药品库存不足，药品ID: %d，需要: %s，可用: %d",
                drugId, required.toString(), available);
        return new PrescriptionException(400, msg);
    }
}