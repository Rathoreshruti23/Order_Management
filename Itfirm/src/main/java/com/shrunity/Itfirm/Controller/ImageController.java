package com.shrunity.Itfirm.Controller;

import com.shrunity.Itfirm.Service.ImageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;

/** Product photos: anyone can see them, and SecurityConfig lets only admins add them. */
@RestController
@RequiredArgsConstructor
public class ImageController {

    private final ImageService imageService;

    /** Returns the address to save as a product's image, relative to /api. */
    @PostMapping("/api/admin/images")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> upload(@RequestParam MultipartFile file) throws IOException {
        return Map.of("image", "/images/" + imageService.save(file.getBytes()));
    }

    @GetMapping("/api/images/{id}")
    public ResponseEntity<byte[]> show(@PathVariable String id) {
        return imageService.find(id)
                .map(image -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(image.getContentType()))
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                        .body(image.getContent()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
