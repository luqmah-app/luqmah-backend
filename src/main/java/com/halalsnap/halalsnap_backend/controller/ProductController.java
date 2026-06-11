package com.halalsnap.halalsnap_backend.controller;

import com.halalsnap.halalsnap_backend.model.Product;
import com.halalsnap.halalsnap_backend.service.ProductService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/products")
public class ProductController {
    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping("/scan/{barcode}")
    public ResponseEntity<Product> scan(@PathVariable String barcode) {
        Product product = productService.scanProduct(barcode);
        if (product == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(product);
    }
}
