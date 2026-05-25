package com.pharmacy.system.entity.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

public class DailyUsageDTO {
    @Getter
    @Setter
    private Long drugId;
    @Getter
    @Setter
    private LocalDate date;
    @Getter
    @Setter
    private Integer quantity;

    public DailyUsageDTO() {
    }

    public DailyUsageDTO(LocalDate date, Integer quantity) {
        this.date = date;
        this.quantity = quantity;
    }

}