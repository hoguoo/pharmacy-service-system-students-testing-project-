package com.pharmacy.system.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import java.util.*;

@Service
public class PurchasePredictionClient {

    @Value("${prediction.service.url:http://localhost:5000/predict}")
    private String predictionUrl;

    @Value("${prediction.service.batch.url:http://localhost:5000/predict/batch}")
    private String batchPredictionUrl;

    private final RestTemplate restTemplate = new RestTemplate();

    // 原有单个预测方法保持不变
    public Double predictUsage(Long drugId, List<Integer> pastUsage, int daysToPredict) {
        if (pastUsage == null || pastUsage.isEmpty()) {
            return 0.0;
        }
        Map<String, Object> request = new HashMap<>();
        request.put("drug_id", drugId);
        request.put("past_usage", pastUsage);
        request.put("days_to_predict", daysToPredict);
        try {
            Map<String, Object> response = restTemplate.postForObject(predictionUrl, request, Map.class);
            if (response != null && response.containsKey("predicted_usage")) {
                return ((Number) response.get("predicted_usage")).doubleValue();
            }
        } catch (Exception e) {
            System.err.println("预测服务调用失败: " + e.getMessage());
        }
        return 0.0;
    }

    /**
     * 批量预测：一次请求获取所有药品的预测用量
     * @param drugUsageMap key=drugId, value=该药品的过去用量列表
     * @param daysToPredict 预测天数
     * @return Map<drugId, predictedUsage>
     */
    public Map<Long, Double> predictBatch(Map<Long, List<Integer>> drugUsageMap, int daysToPredict) {
        if (drugUsageMap == null || drugUsageMap.isEmpty()) {
            return Collections.emptyMap();
        }

        // 构建请求体
        List<Map<String, Object>> items = new ArrayList<>();
        for (Map.Entry<Long, List<Integer>> entry : drugUsageMap.entrySet()) {
            Map<String, Object> item = new HashMap<>();
            item.put("drug_id", entry.getKey());
            item.put("past_usage", entry.getValue());
            item.put("days_to_predict", daysToPredict);
            items.add(item);
        }

        Map<String, Object> request = new HashMap<>();
        request.put("items", items);

        try {
            // 发送批量请求，返回 List<Map>
            List<Map<String, Object>> response = restTemplate.postForObject(
                    batchPredictionUrl, request, List.class);

            Map<Long, Double> result = new HashMap<>();
            if (response != null) {
                for (Map<String, Object> obj : response) {
                    Long drugId = ((Number) obj.get("drug_id")).longValue();
                    Double predicted = ((Number) obj.get("predicted_usage")).doubleValue();
                    result.put(drugId, predicted);
                }
            }
            return result;
        } catch (Exception e) {
            System.err.println("批量预测服务调用失败: " + e.getMessage());
            // 降级：回退到单个预测（保证可用性）
            return predictBatchFallback(drugUsageMap, daysToPredict);
        }
    }

    // 降级方法：并发调用原有的单个预测
    private Map<Long, Double> predictBatchFallback(Map<Long, List<Integer>> drugUsageMap, int daysToPredict) {
        Map<Long, Double> result = new HashMap<>();
        for (Map.Entry<Long, List<Integer>> entry : drugUsageMap.entrySet()) {
            Double predicted = predictUsage(entry.getKey(), entry.getValue(), daysToPredict);
            result.put(entry.getKey(), predicted);
        }
        return result;
    }
}