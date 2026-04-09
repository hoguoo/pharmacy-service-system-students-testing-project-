// src/main/java/com/pharmacy/system/common/utils/ExpiryWarningUtil.java
package com.pharmacy.system.common.utils;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

@Slf4j
@Component
public class ExpiryWarningUtil {

    private static final int WARNING_DAYS = 90;   // 90天内过期预警
    private static final int DANGER_DAYS = 30;    // 30天内过期危险

    /**
     * 计算距离过期天数
     */
    public int calculateDaysToExpiry(LocalDate expiryDate) {
        if (expiryDate == null) {
            return Integer.MAX_VALUE;
        }

        LocalDate today = LocalDate.now();
        return (int) ChronoUnit.DAYS.between(today, expiryDate);
    }

    /**
     * 获取效期预警级别
     */
    public int getExpiryWarningLevel(LocalDate expiryDate) {
        if (expiryDate == null) {
            return 0;
        }

        int daysToExpiry = calculateDaysToExpiry(expiryDate);

        if (daysToExpiry < 0) {
            return 3; // 已过期
        } else if (daysToExpiry <= DANGER_DAYS) {
            return 2; // 危险（30天内过期）
        } else if (daysToExpiry <= WARNING_DAYS) {
            return 1; // 预警（90天内过期）
        } else {
            return 0; // 正常
        }
    }

    /**
     * 获取预警级别描述
     */
    public String getWarningLevelDesc(int warningLevel) {
        switch (warningLevel) {
            case 0 -> {
                return "正常";
            }
            case 1 -> {
                return "预警";
            }
            case 2 -> {
                return "危险";
            }
            case 3 -> {
                return "已过期";
            }
            default -> {
                return "未知";
            }
        }
    }
}