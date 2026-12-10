package com.doza.gcbenchmarklab.service;

import com.doza.gcbenchmarklab.model.OrderEvent;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.List;
//  import java.util.stream.Collectors;

@Service
public class OrderBatchProcessor {

    private final CatalogCacheService catalogService;
    private final ObjectMapper objectMapper;


//    public OrderBatchProcessor(CatalogCacheService catalogService) {
//        this.catalogService = catalogService;
//    }

    public OrderBatchProcessor(CatalogCacheService catalogService, ObjectMapper objectMapper) {
        this.catalogService = catalogService;
        this.objectMapper = objectMapper;
    }

//    // Intentional "dirty" allocations:
//    // 1. Creating an ObjectMapper for each batch
//    // 2. String.format and intermediate collections within a Stream
//    public int processOrders(List<String> rawJsonOrders) {
//        ObjectMapper localMapper = new ObjectMapper();
//
//        List<String> processedLines = rawJsonOrders.stream()
//                .map(json -> parseOrder(localMapper, json))
//                .filter(order -> {
//                    var product = catalogService.getProduct(order.productId());
//                    return product != null && order.quantity().compareTo(BigDecimal.ZERO) > 0;
//                })
//                .map(order -> String.format(
//                        "ORDER_%d|PROD_%d",
//                        order.orderId(),
//                        order.productId()))
//                .collect(Collectors.toList());
//
//        if (!processedLines.isEmpty() && processedLines.size() % 20 == 0) {
//            catalogService.refreshRandomProduct();
//        }
//
//        return String.join(";", processedLines).length();
//    }


    // single StringBuilder with a pre-allocated buffer instead of Stream + Collectors.toList() + String.join()
    public int processOrders(List<String> rawJsonOrders) {
        StringBuilder sb = new StringBuilder(rawJsonOrders.size() * 32);
        int validCount = 0;

        for (String rawJsonOrder : rawJsonOrders) {
            OrderEvent order = parseOrder(rawJsonOrder);
            var product = catalogService.getProduct(order.productId());

            if (product != null && order.quantity().compareTo(BigDecimal.ZERO) > 0) {
                if (validCount > 0) {
                    sb.append(';');
                }
                sb.append("ORDER_").append(order.orderId())
                        .append("|PROD_").append(order.productId());
                validCount++;
            }
        }

        if (validCount > 0 && validCount % 20 == 0) {
            catalogService.refreshRandomProduct();
        }
        return sb.length();
    }

//    private OrderEvent parseOrder(ObjectMapper mapper, String json) {
//        try {
//            return mapper.readValue(json, OrderEvent.class);
//        } catch (Exception e) {
//            return new OrderEvent(1L, 1L, BigDecimal.ONE);
//        }
//    }

    private OrderEvent parseOrder(String json) {
        try {
            return objectMapper.readValue(json, OrderEvent.class);
        } catch (Exception e) {
            return new OrderEvent(1L, 1L, BigDecimal.ONE);
        }
    }
}
