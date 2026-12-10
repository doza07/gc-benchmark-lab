package com.doza.gcbenchmarklab.service;

import com.doza.gcbenchmarklab.model.ProductItem;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class CatalogCacheService {

    private static final int CATALOG_SIZE = 1_000_000;
    private final Map<Long, ProductItem> catalog = new ConcurrentHashMap<>(CATALOG_SIZE);

    @PostConstruct
    public void initCatalog() {
        for (long i = 0; i < CATALOG_SIZE; i++) {
            catalog.put(i, new ProductItem(
                    i,
                    "NAME: " + i,
                    ("DESCRIPTION: " + i).repeat(8), // repeat - For make object more heavy
                    BigDecimal.valueOf(ThreadLocalRandom.current().nextDouble(1.0, 10000.0)),
                    Instant.now()
            ));
        }
        System.out.println("Catalog loaded: " + catalog.size() + " items.");
    }

    // Update some record for create garbage
    public void refreshRandomProduct() {
        long id = ThreadLocalRandom.current().nextLong(CATALOG_SIZE);
        catalog.put(id, new ProductItem(
                id,
                "NAME: " + id + " - UPDATE",
                ("DESCRIPTION: " + id + " - UPDATE").repeat(8), // repeat - For make object more heavy
                BigDecimal.valueOf(ThreadLocalRandom.current().nextDouble(1.0, 10000.0)),
                Instant.now()
        ));
    }

    public ProductItem getProduct(long id) {
        return catalog.get(id % CATALOG_SIZE);
    }
}
