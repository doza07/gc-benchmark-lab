package com.doza.gcbenchmarklab;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.IntStream;

public class Main {
    public static void main(String[] args) {
        List<String> SAMPLE_ORDERS = IntStream.range(1, 500)
                .mapToObj(i -> "{\"orderId\":" + i
                        + ",\"productId\":" + (ThreadLocalRandom.current().nextInt(1, i + 1))
                        + ",\"quantity\":2}")
                .toList();

        System.out.println(SAMPLE_ORDERS);

    }
}
