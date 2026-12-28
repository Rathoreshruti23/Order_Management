package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.Repository.UploadedImageRepository;
import com.shrunity.Itfirm.entity.UploadedImage;
import com.shrunity.Itfirm.exception.InvalidImageException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.Locale;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ImageService {

    private static final int MAX_SIDE = 6000; // pixels

    private final UploadedImageRepository imageRepository;

    /** Stores the photo and returns its ID. */
    public String save(byte[] content) {
        String contentType = contentType(content);
        String id = id(content);
        if (!imageRepository.existsById(id)) {
            imageRepository.save(new UploadedImage(id, contentType, content));
        }
        return id;
    }

    public Optional<UploadedImage> find(String id) {
        return imageRepository.findById(id);
    }

    // Goes by what the file holds, not by the name or type the browser gave it
    private static String contentType(byte[] content) {
        try (ImageInputStream in = new MemoryCacheImageInputStream(new ByteArrayInputStream(content))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (readers.hasNext()) {
                ImageReader reader = readers.next();
                try {
                    String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                    if (format.equals("jpeg") || format.equals("png")) {
                        reader.setInput(in);
                        if (reader.getWidth(0) > MAX_SIDE || reader.getHeight(0) > MAX_SIDE) {
                            throw new InvalidImageException("That photo is too large. Use at most "
                                    + MAX_SIDE + " pixels on each side.");
                        }
                        return "image/" + format;
                    }
                } finally {
                    reader.dispose();
                }
            }
        } catch (IOException e) {
            // damaged file: refused below
        }
        throw new InvalidImageException("That file isn't a photo we can use. Choose a JPEG or PNG.");
    }

    private static String id(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content), 0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // every Java version has SHA-256
        }
    }
}
