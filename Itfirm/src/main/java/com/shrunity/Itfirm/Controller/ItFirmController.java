package com.shrunity.Itfirm.Controller;

import com.shrunity.Itfirm.DTO.ProductDTO;
import com.shrunity.Itfirm.Service.ProductService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/product")
@Validated //automatic validation on incoming requests so that Spring can automatically
// check fields based on annotations like @NotNull, @Size, @Min
public class ItFirmController {
    @Autowired
    ProductService service;

    //read : get mapping : all product
    @GetMapping
    public ResponseEntity<Page<ProductDTO>> getAllProducts(
            @PageableDefault(size=10,page=0)Pageable pageable){
        Page<ProductDTO> productDTO = service.getAll(pageable);
        return ResponseEntity.ok(productDTO);
    }

    //read: by id
    @GetMapping("/{id}")
    public ResponseEntity<ProductDTO> getById(@PathVariable Long id){
        ProductDTO productDTO=service.get(id);
        return ResponseEntity.ok(productDTO);
    }
//    @GetMapping("/hello")
//    public String sayHello() {
//        return "Hello, DevTools Test!";
//    }

    //create : post mapping (changing products is for admins only)
    @PostMapping("/create")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<String> createProduct(@Validated @RequestBody ProductDTO productDTO) {
        service.create(productDTO);
        return new ResponseEntity<>("Successfully Added the given product", HttpStatus.CREATED);
    }


    //update by id
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ProductDTO> updateProductId(@PathVariable Long id , @RequestBody ProductDTO productDTO){
        ProductDTO productDTO1 = service.updateById(id , productDTO);
        return ResponseEntity.ok(productDTO1);
    }

    //delete by id
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<String> deleteProductById(@PathVariable Long id){
        service.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    //delete all product
    @DeleteMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<String> deleteAllProduct(){
        service.deleteAll();
        return ResponseEntity.ok("Succesfully deleted all items");
    }
}