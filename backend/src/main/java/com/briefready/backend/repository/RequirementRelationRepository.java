package com.briefready.backend.repository;

import com.briefready.backend.entity.RequirementRelation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RequirementRelationRepository extends JpaRepository<RequirementRelation, UUID> {
    List<RequirementRelation> findByProjectId(UUID projectId);
}
