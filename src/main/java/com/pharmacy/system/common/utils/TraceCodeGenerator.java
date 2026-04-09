// src/main/java/com/pharmacy/system/common/utils/TraceCodeGenerator.java
package com.pharmacy.system.common.utils;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import java.util.concurrent.ThreadLocalRandom;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import java.util.Random;
@Slf4j
@Component
public class TraceCodeGenerator {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    /**
     * 生成批次追溯码前缀
     */
    public String generateBatchTracePrefix(String batchNumber) {
        String datePart = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        String randomPart = String.format("%03d", ThreadLocalRandom.current().nextInt(1000));

        // 取批次号前4位，不足补0
        String batchPart = batchNumber.length() >= 4
                ? batchNumber.substring(0, 4)
                : String.format("%-4s", batchNumber).replace(' ', '0');

        return batchPart + datePart + randomPart;
    }

    /**
     * 为单个药品生成追溯码
     */
    public String generateDrugTraceCode(Long drugId, String batchNumber, int sequence) {
        try {
            String baseString = drugId + "-" + batchNumber + "-" + sequence + "-" + System.currentTimeMillis() + "-" + new Random().nextInt(1000);
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(baseString.getBytes());

            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }

            // 取前20位作为追溯码
            String traceCode = sb.toString().substring(0, 20).toUpperCase();
            return "TRACE-" + traceCode;
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("生成追溯码失败", e);
        }
    }
}
