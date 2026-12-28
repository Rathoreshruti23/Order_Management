package com.shrunity.Itfirm.Controller;

import com.shrunity.Itfirm.DTO.response.StoreProductResponse;
import com.shrunity.Itfirm.Service.StoreProductService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Public catalogue used by the React storefront. Managing products stays on /api/product. */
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
}
