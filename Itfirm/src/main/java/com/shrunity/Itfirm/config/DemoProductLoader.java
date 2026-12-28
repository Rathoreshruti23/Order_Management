package com.shrunity.Itfirm.config;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shrunity.Itfirm.Repository.ProductRepository;
import com.shrunity.Itfirm.Repository.ProductStockRepository;
import com.shrunity.Itfirm.entity.Product;
import com.shrunity.Itfirm.entity.ProductStock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/** Dev only: fills an empty storefront with demo products. */
@Component
@Profile("dev")
@RequiredArgsConstructor
@Slf4j
public class DemoProductLoader implements CommandLineRunner {

    private static final int DEMO_STOCK = 10; // of each size and colour

    private final ProductRepository productRepository;
    private final ProductStockRepository stockRepository;
    private final ObjectMapper objectMapper;

    @Override
    public void run(String... args) throws IOException {
        if (productRepository.existsByCategoryIsNotNull()) {
            return;
        }
        try (InputStream json = new ClassPathResource("demo-products.json").getInputStream()) {
            List<Product> products = objectMapper.readValue(json, new TypeReference<>() { });
            productRepository.saveAll(products);
            stockRepository.saveAll(products.stream()
                    .flatMap(p -> p.getSizes().stream()
                            .flatMap(size -> p.getColors().stream()
                                    .map(color -> new ProductStock(p, size, color.name(), DEMO_STOCK))))
                    .toList());
            log.info("Loaded {} demo storefront products", products.size());
        }
    }
}
