package com.stockwise.dto;

import java.util.List;

public record DemoForecastEngineRequest(
        Long targetProductId,
        List<DemoProductMetadata> products
) {

    public record DemoProductMetadata(
            Long productId,
            String category
    ) {
    }
}
