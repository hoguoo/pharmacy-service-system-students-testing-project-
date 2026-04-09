package com.pharmacy.system.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class PurchasePredictionClient {

    @Value("${prediction.service.url:http://localhost:5000/predict}")
    private String predictionUrl;

    private final RestTemplate restTemplate = new RestTemplate();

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
}