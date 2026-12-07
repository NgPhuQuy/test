package com.eeasyshopping.shopservice.controller;

import com.eeasyshopping.shopservice.dto.MediaUploadResponse;
import com.eeasyshopping.shopservice.security.AuthenticatedUser;
import com.eeasyshopping.shopservice.security.SecurityUtils;
import com.eeasyshopping.shopservice.service.MediaService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/media")
public class MediaController {

    private final MediaService mediaService;

    public MediaController(MediaService mediaService) {
        this.mediaService = mediaService;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MediaUploadResponse> upload(
            Authentication authentication,
            @RequestParam("file") MultipartFile file
    ) {
        AuthenticatedUser user = SecurityUtils.requireUser(authentication);
        MediaUploadResponse response = mediaService.upload(user.userId(), file);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
