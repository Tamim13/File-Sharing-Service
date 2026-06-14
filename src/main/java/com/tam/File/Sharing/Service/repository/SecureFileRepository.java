package com.tam.File.Sharing.Service.repository;

import com.tam.File.Sharing.Service.model.SecureFile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface SecureFileRepository extends JpaRepository<SecureFile, String> {
    Optional<SecureFile> findByOtp(String otp);
    List<SecureFile> findAllByExpiryTimeBefore(LocalDateTime time);
}
