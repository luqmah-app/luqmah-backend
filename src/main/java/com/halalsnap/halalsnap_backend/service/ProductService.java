package com.halalsnap.halalsnap_backend.service;

import com.halalsnap.halalsnap_backend.dto.OpenFoodFactsResponse;
import com.halalsnap.halalsnap_backend.model.Product;
import com.halalsnap.halalsnap_backend.model.ProductStatus;
import com.halalsnap.halalsnap_backend.repository.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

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
        } else {
            Product product = new Product();
            product.setBarcode(barcode);
            product.setName(response.getProduct().getProductName());
            product.setCompany(response.getProduct().getBrands());
            product.setIngredients(response.getProduct().getIngredientsText());
            product.setStatus(ProductStatus.UNKNOWN);
            return productRepository.save(product);
        }
    }
}
