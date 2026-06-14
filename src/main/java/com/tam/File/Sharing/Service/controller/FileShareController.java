package com.tam.File.Sharing.Service.controller;

import com.tam.File.Sharing.Service.model.SecureFile;
import com.tam.File.Sharing.Service.service.FileShareService;
import org.springframework.core.io.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.MalformedURLException;
import java.nio.file.Path;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class FileShareController {

    private final FileShareService fileShareService;

    public FileShareController(FileShareService fileShareService) {
        this.fileShareService = fileShareService;
    }

    // 1. POST Endpoint: Handle uploads, return numeric OTP
    @PostMapping("/upload")
    public ResponseEntity<?> uploadFile(@RequestParam("file") MultipartFile file) throws Exception {
        SecureFile storedFile = fileShareService.storeFile(file);

        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "message", "File uploaded successfully. Valid for 10 minutes.",
                "otp", storedFile.getOtp(),
                "expires_at", storedFile.getExpiryTime().toString()
        ));
    }

    // 2. GET Endpoint: Accept OTP via request parameter, exchange for private download URL
    @GetMapping("/verify-otp")
    public ResponseEntity<?> verifyOtp(@RequestParam("otp") String otp) {
        SecureFile secureFile = fileShareService.verifyAndBurnOtp(otp);

        // Generate the distinct public file retrieval route using the UUID instance identifier
        String downloadUrl = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/download/")
                .path(secureFile.getId())
                .toUriString();

        return ResponseEntity.ok(Map.of(
                "message", "OTP Verified Successfully. Access token expended.",
                "download_link", downloadUrl,
                "file_name", secureFile.getOriginalName(),
                "file_size_bytes", secureFile.getFileSize(),
                "link_expires_at", secureFile.getExpiryTime().toString()
        ));
    }

    // 3. GET Endpoint: Actual public transmission download execution link
    @GetMapping("/download/{id}")
    public ResponseEntity<Resource> downloadFile(@PathVariable("id") String id, HttpServletRequest request) throws MalformedURLException {
        SecureFile secureFile = fileShareService.getValidFileRecord(id);
        Path filePath = fileShareService.loadFileAsResource(secureFile.getStorageFileName());
        Resource resource = new UrlResource(filePath.toUri());

        if (!resource.exists()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }

        // Determine content-type fallback
        String contentType = secureFile.getContentType();
        if (contentType == null) {
            contentType = "application/octet-stream";
        }

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + secureFile.getOriginalName() + "\"")
                .body(resource);
    }
}