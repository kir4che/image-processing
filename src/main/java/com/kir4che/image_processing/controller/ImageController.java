package com.kir4che.image_processing.controller;

import com.kir4che.image_processing.service.ImageProcessingService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/api/v1/image")
public class ImageController {

    private final ImageProcessingService imageProcessingService;

    public ImageController(ImageProcessingService imageProcessingService) {
        this.imageProcessingService = imageProcessingService;
    }

    @PostMapping(value = "/filter",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> applyFilter(
            @RequestParam("image") MultipartFile imageFile,
            @RequestParam("filter") String filter,
            @RequestParam(value = "value",
                    defaultValue = "0") int value) throws IOException {
        byte[] image = imageProcessingService.applyFilter(imageFile, filter, value);
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).body(image);
    }
}
