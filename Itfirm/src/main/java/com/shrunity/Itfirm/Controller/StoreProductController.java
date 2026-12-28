package com.shrunity.Itfirm.Controller;

import com.shrunity.Itfirm.DTO.request.StoreProductRequest;
import com.shrunity.Itfirm.DTO.response.StoreProductResponse;
import com.shrunity.Itfirm.Service.StoreProductService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The React storefront's catalogue: anyone can read it, only admins can change it. */
@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class StoreProductController {

    private final StoreProductService service;

    @GetMapping
    public List<StoreProductResponse> list(@RequestParam(required = false) String category,
                                           @RequestParam(required = false) String q,
                                           @RequestParam(required = false) String sort,
                                           @RequestParam(required = false) Integer maxPrice,
                                           @RequestParam(required = false) Boolean trending,
                                           @RequestParam(required = false) Boolean isNew,
                                           @RequestParam(required = false) Integer limit) {
        return service.list(new StoreProductService.Filter(category, q, sort, maxPrice, trending, isNew, limit));
    }

    @GetMapping("/{id}")
    public StoreProductResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public StoreProductResponse create(@Valid @RequestBody StoreProductRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public StoreProductResponse update(@PathVariable Long id, @Valid @RequestBody StoreProductRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
