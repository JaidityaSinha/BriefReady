package com.briefready.backend.repository;

import com.briefready.backend.entity.Project;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProjectRepository extends JpaRepository<Project, UUID> {

    List<Project> findByDeletedAtIsNullOrderByUpdatedAtDesc();

    Optional<Project> findByIdAndDeletedAtIsNull(UUID projectId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select project from Project project where project.id = :projectId and project.deletedAt is null")
    Optional<Project> findByIdForUpdate(@Param("projectId") UUID projectId);
}
