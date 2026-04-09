package com.pharmacy.system.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pharmacy.system.common.Result;
import com.pharmacy.system.entity.Patient;
import com.pharmacy.system.entity.query.PatientQuery;
import com.pharmacy.system.service.PatientService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/patient")
@RequiredArgsConstructor
public class PatientController {

    private final PatientService patientService;

    @Operation(summary = "分页查询患者")
    @GetMapping("/page")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('DOCTOR')")
    public Result<IPage<Patient>> pageQuery(@Valid PatientQuery query) {
        return Result.success(patientService.pageQuery(query));
    }

    @Operation(summary = "根据ID查询患者")
    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('DOCTOR')")
    public Result<Patient> getById(@PathVariable Long id) {
        Patient patient = patientService.getById(id);
        if (patient == null || patient.getIsDeleted() == 1) {
            return Result.fail("患者不存在");
        }
        return Result.success(patient);
    }

    @Operation(summary = "新增患者")
    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('DOCTOR')")
    public Result<Boolean> addPatient(@Valid @RequestBody Patient patient) {
        return Result.success(patientService.addPatient(patient));
    }

    @Operation(summary = "更新患者信息")
    @PutMapping
    @PreAuthorize("hasRole('ADMIN') or hasRole('PHARMACIST') or hasRole('DOCTOR')")
    public Result<Boolean> updatePatient(@Valid @RequestBody Patient patient) {
        return Result.success(patientService.updatePatient(patient));
    }

    @Operation(summary = "删除患者（逻辑删除）")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Boolean> deletePatient(@PathVariable Long id) {
        return Result.success(patientService.removeById(id));
    }
}