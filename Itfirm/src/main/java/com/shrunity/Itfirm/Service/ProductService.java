
package com.shrunity.Itfirm.Service;

        import com.shrunity.Itfirm.DTO.ProductDTO;

        import org.springframework.data.domain.Page;
        import org.springframework.data.domain.Pageable;

public interface ProductService {
    ProductDTO create(ProductDTO productDTO);
    ProductDTO get(Long id);
    Page<ProductDTO> getAll(Pageable pageable);
    ProductDTO updateById(Long id, ProductDTO productDTO);
    String deleteById(Long id);
    String deleteAll();
}
