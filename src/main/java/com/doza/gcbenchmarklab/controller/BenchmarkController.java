package com.doza.gcbenchmarklab.controller;

import com.doza.gcbenchmarklab.model.ProductItem;
import com.doza.gcbenchmarklab.service.CatalogCacheService;
import com.doza.gcbenchmarklab.service.OrderBatchProcessor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.IntStream;

@RestController
@RequestMapping("/api")
public class BenchmarkController {

    private final CatalogCacheService catalogService;
    private final OrderBatchProcessor orderProcessor;

    List<String> SAMPLE_ORDERS = IntStream.range(1, 500)
            .mapToObj(i -> "{\"orderId\":" + i
                    + ",\"productId\":" + (ThreadLocalRandom.current().nextInt(1, i + 1))
                    + ",\"quantity\":2}")
            .toList();

    public BenchmarkController(CatalogCacheService catalogService, OrderBatchProcessor orderProcessor) {
        this.catalogService = catalogService;
        this.orderProcessor = orderProcessor;
    }

    // Path 1: Background batch processing (creates garbage in the Young Gen)
    @PostMapping("/orders/batch")
    public int ingestOrders() {
        return orderProcessor.processOrders(SAMPLE_ORDERS);
    }

    // Path 2: User catalog request (used to measure p99 latency and RPS)
    @GetMapping("/products/random")
    public ProductItem getRandomProduct() {
        long id = ThreadLocalRandom.current().nextLong(1_000_000);
        return catalogService.getProduct(id);
    }
}
