package com.eduoliva.portfolioapi.repository;

import com.eduoliva.portfolioapi.entity.TrustedDevice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface TrustedDeviceRepository extends JpaRepository<TrustedDevice, Long> {

    List<TrustedDevice> findAllByOrderByCreatedAtAsc();

    Optional<TrustedDevice> findByDeviceId(String deviceId);

    void deleteByExpiresAtLessThanEqual(Instant now);
}
