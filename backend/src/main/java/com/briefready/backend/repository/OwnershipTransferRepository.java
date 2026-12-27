package com.briefready.backend.repository;

import com.briefready.backend.entity.OwnershipTransfer;
import com.briefready.backend.enums.OwnershipTransferStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OwnershipTransferRepository extends JpaRepository<OwnershipTransfer, UUID> {
    Optional<OwnershipTransfer> findByTokenHash(String tokenHash);
    List<OwnershipTransfer> findByProjectIdAndStatus(UUID projectId, OwnershipTransferStatus status);
    void deleteByProjectId(UUID projectId);
}
