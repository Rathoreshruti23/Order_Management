package com.shrunity.Itfirm.Repository;

import com.shrunity.Itfirm.entity.UploadedImage;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UploadedImageRepository extends JpaRepository<UploadedImage, String> {
}
