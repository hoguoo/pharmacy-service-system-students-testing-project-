package com.pharmacy.system.entity.dto;

import java.time.LocalDate;

public class DailyUsageDTO {
    private LocalDate date;
    private Integer quantity;

    public DailyUsageDTO() {
    }

    public DailyUsageDTO(LocalDate date, Integer quantity) {
        this.date = date;
        this.quantity = quantity;
    }

    public LocalDate getDate() {
        return date;
    }

    public void setDate(LocalDate date) {
        this.date = date;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }
}