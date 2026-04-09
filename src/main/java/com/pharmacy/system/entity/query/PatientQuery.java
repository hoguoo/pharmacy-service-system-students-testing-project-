package com.pharmacy.system.entity.query;

import lombok.Data;

@Data
public class PatientQuery {
    private Integer pageNum = 1;
    private Integer pageSize = 10;
    private String name;
    private String phone;
    private Integer gender;
}