package com.briefready.backend.repository;

import com.briefready.backend.entity.BriefVersion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface BriefVersionRepository extends JpaRepository<BriefVersion, UUID> {

    List<BriefVersion> findByProjectIdOrderByVersionNumberDesc(UUID projectId);
}
