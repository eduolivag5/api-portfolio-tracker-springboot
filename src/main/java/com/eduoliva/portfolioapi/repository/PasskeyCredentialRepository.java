package com.eduoliva.portfolioapi.repository;

import com.eduoliva.portfolioapi.entity.PasskeyCredential;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PasskeyCredentialRepository extends JpaRepository<PasskeyCredential, Long> {

    List<PasskeyCredential> findAllByOrderByCreatedAtAsc();

    Optional<PasskeyCredential> findByCredentialId(String credentialId);

    boolean existsByCredentialId(String credentialId);
}
