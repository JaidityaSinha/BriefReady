package com.briefready.backend.service;

import com.briefready.backend.util.UtcDateTime;

import com.briefready.backend.enums.AdversarialRunStatus;
import com.briefready.backend.repository.AdversarialRunRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.UUID;

@Service
public class AdversarialStalenessService {
    private final AdversarialRunRepository runs;
    public AdversarialStalenessService(AdversarialRunRepository runs){this.runs=runs;}
    @Transactional
    public void markProjectStale(UUID projectId,String reason){
        LocalDateTime now=UtcDateTime.now();
        runs.findByProjectIdOrderByCreatedAtDesc(projectId).stream()
                .filter(run->Set.of(AdversarialRunStatus.COMPLETED,AdversarialRunStatus.PARTIALLY_COMPLETED).contains(run.getStatus()))
                .filter(run->!run.isStale())
                .forEach(run->{run.setStale(true);run.setStaleReason(reason);run.setStaleAt(now);});
    }
}
