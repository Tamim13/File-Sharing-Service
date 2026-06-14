package com.tam.File.Sharing.Service.service;

import com.tam.File.Sharing.Service.model.SecureFile;
import com.tam.File.Sharing.Service.repository.SecureFileRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Random;
import java.util.UUID;

@Service
public class FileShareService {

    private final SecureFileRepository repository;
    private final Path storageLocation;

    public FileShareService(SecureFileRepository repository, @Value("${file.upload-dir}") String uploadDir) {
        this.repository = repository;
        this.storageLocation = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    @PostConstruct
    public void init() throws IOException {
        Files.createDirectories(this.storageLocation);
    }

    public SecureFile storeFile(MultipartFile file) throws IOException {
        if (file.isEmpty()) {
            throw new IllegalArgumentException("Cannot store an empty file.");
        }

        String fileId = UUID.randomUUID().toString();
        String originalFilename = file.getOriginalFilename();
        String extension = "";

        if (originalFilename != null && originalFilename.contains(".")) {
            extension = originalFilename.substring(originalFilename.lastIndexOf("."));
        }
        String storageFileName = fileId + extension;

        // Save file physically to local disk
        Path targetLocation = this.storageLocation.resolve(storageFileName);
        Files.copy(file.getInputStream(), targetLocation, StandardCopyOption.REPLACE_EXISTING);

        // Populate Metadata
        SecureFile secureFile = new SecureFile();
        secureFile.setId(fileId);
        secureFile.setOriginalName(originalFilename);
        secureFile.setStorageFileName(storageFileName);
        secureFile.setContentType(file.getContentType());
        secureFile.setFileSize(file.getSize());
        secureFile.setOtp(generateNumericOTP());
        secureFile.setOtpUsed(false);
        secureFile.setExpiryTime(LocalDateTime.now().plusMinutes(10)); // Strict 10-minute validity

        return repository.save(secureFile);
    }

    public SecureFile verifyAndBurnOtp(String otp) {
        SecureFile secureFile = repository.findByOtp(otp)
                .orElseThrow(() -> new NoSuchElementException("Invalid or expired OTP."));

        if (secureFile.isOtpUsed()) {
            throw new IllegalStateException("OTP has already been used.");
        }
        if (LocalDateTime.now().isAfter(secureFile.getExpiryTime())) {
            throw new IllegalStateException("The file sharing session lifetime has expired.");
        }

        // Invalidate OTP immediately upon validation
        secureFile.setOtpUsed(true);
        return repository.save(secureFile);
    }

    public SecureFile getValidFileRecord(String id) {
        SecureFile secureFile = repository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("File not found or has been deleted."));

        if (LocalDateTime.now().isAfter(secureFile.getExpiryTime())) {
            throw new IllegalStateException("Access denied. The download link window has expired.");
        }
        return secureFile;
    }

    public Path loadFileAsResource(String fileName) {
        return this.storageLocation.resolve(fileName).normalize();
    }

    private String generateNumericOTP() {
        Random random = new Random();
        int otpNum = 100000 + random.nextInt(900000);
        return String.valueOf(otpNum);
    }

    /**
     * CRON SCHEDULER: Runs every minute on the minute to scrub files and entities
     */
    @Scheduled(cron = "0 * * * * *")
    public void purgeExpiredFiles() {
        List<SecureFile> expiredFiles = repository.findAllByExpiryTimeBefore(LocalDateTime.now());

        for (SecureFile file : expiredFiles) {
            try {
                Path filePath = this.storageLocation.resolve(file.getStorageFileName()).normalize();
                File physicalFile = filePath.toFile();

                if (physicalFile.exists()) {
                    if (physicalFile.delete()) {
                        System.out.println("[Scheduler] Deleted expired local storage asset: " + file.getStorageFileName());
                    }
                }
                repository.delete(file);
                System.out.println("[Scheduler] Cleared record tracking entry ID: " + file.getId());
            } catch (Exception e) {
                System.err.println("[Scheduler Error] Failed cleaning up file metadata record: " + file.getId());
            }
        }
    }
}