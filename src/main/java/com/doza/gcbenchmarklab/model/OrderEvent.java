package com.doza.gcbenchmarklab.model;

import java.math.BigDecimal;

public record OrderEvent(
        long orderId,
        long productId,
        BigDecimal quantity
) {}