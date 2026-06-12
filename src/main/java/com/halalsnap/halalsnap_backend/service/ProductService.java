package com.halalsnap.halalsnap_backend.service;

import com.halalsnap.halalsnap_backend.dto.AiAnalysisResponse;
import com.halalsnap.halalsnap_backend.dto.OpenFoodFactsResponse;
import com.halalsnap.halalsnap_backend.model.Product;
import com.halalsnap.halalsnap_backend.model.ProductStatus;
import com.halalsnap.halalsnap_backend.repository.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.Optional;

@Service
public class ProductService {
    private final ProductRepository productRepository;
    private final RestClient restClient;

    public ProductService(ProductRepository productRepository) {
        this.productRepository = productRepository;
        this.restClient = RestClient.create();
    }

    public Product scanProduct(String barcode) {
        Optional<Product> existingProduct = productRepository.findByBarcode(barcode);
        return existingProduct.orElseGet(() -> fetchFromOpenFoodFacts(barcode));
    }

    private Product fetchFromOpenFoodFacts(String barcode) {
        String url = "https://world.openfoodfacts.org/api/v0/product/" + barcode + ".json";

        OpenFoodFactsResponse response = restClient.get()
                .uri(url)
                .retrieve()
                .body(OpenFoodFactsResponse.class);

        if (response == null || response.getProduct() == null) {
            return null;
        }

        Product product = new Product();
        product.setBarcode(barcode);
        product.setName(response.getProduct().getProductName());
        product.setCompany(response.getProduct().getBrands());
        product.setIngredients(response.getProduct().getIngredientsText());
        product.setStatus(ProductStatus.UNKNOWN);

        Product saved = productRepository.save(product);

        if (saved.getIngredients() != null && !saved.getIngredients().isEmpty()) {
            try {
                AiAnalysisResponse analysis = restClient.post()
                        .uri("http://localhost:8000/analyze")
                        .body(Map.of("ingredients", saved.getIngredients()))
                        .retrieve()
                        .body(AiAnalysisResponse.class);

                if (analysis != null) {
                    saved.setStatus(ProductStatus.valueOf(analysis.getVerdict()));
                    saved = productRepository.save(saved);
                }
            } catch (Exception e) {
                System.err.println("AI service error: " + e.getMessage());
            }
        }

        return saved;
    }
}
