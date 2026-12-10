package com.doza.gcbenchmarklab.model;

import java.math.BigDecimal;
import java.time.Instant;

public record ProductItem(
        long id,
        String name,
        String description,
        BigDecimal price,
        Instant updatedAt
) {}
