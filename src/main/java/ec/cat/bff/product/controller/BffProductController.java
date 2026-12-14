package ec.cat.bff.product.controller;

import ec.cat.bff.product.dto.ProductRequest;
import ec.cat.bff.product.dto.ProductResponse;
import ec.cat.bff.product.service.BffProductService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class BffProductController {

    private final BffProductService bffService;

    @PostMapping
    public ResponseEntity<ProductResponse> create(@Valid @RequestBody ProductRequest request) {
        ProductResponse created = bffService.createProduct(request);
        URI location = URI.create("/api/products/" + created.getId());
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    public ResponseEntity<List<ProductResponse>> getAll() {
        BffProductService.ReadResult<List<ProductResponse>> result = bffService.getAllProducts();
        return ResponseEntity.ok()
                .header("X-Data-Source", result.source())
                .body(result.data());
    }

    @GetMapping("/{id}")
    public ResponseEntity<ProductResponse> getById(@PathVariable String id) {
        BffProductService.ReadResult<ProductResponse> result = bffService.getProductById(id);
        return ResponseEntity.ok()
                .header("X-Data-Source", result.source())
                .body(result.data());
    }

    @PutMapping("/{id}")
    public ResponseEntity<ProductResponse> update(@PathVariable String id, @Valid @RequestBody ProductRequest request) {
        ProductResponse updated = bffService.updateProduct(id, request);
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        bffService.deleteProduct(id);
        return ResponseEntity.noContent().build();
    }
}