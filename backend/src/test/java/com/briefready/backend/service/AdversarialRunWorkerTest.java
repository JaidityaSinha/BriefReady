package com.briefready.backend.service;

import com.briefready.backend.dto.request.AdversarialBriefAiRequestDTO;
import com.briefready.backend.dto.response.AdversarialAiResponseDTO;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.ResourceAccessException;
import tools.jackson.databind.ObjectMapper;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdversarialRunWorkerTest {
    @Test
    void invokesFourIndependentAnalystsInParallelAndKeepsSuccessfulOutputs() throws Exception {
        UUID runId=UUID.randomUUID();
        var state=mock(AdversarialRunStateService.class);
        var ai=mock(AiServiceClient.class);
        var correlation=mock(AdversarialFindingCorrelationService.class);
        when(state.markRunning(runId)).thenReturn("{}");
        when(state.analystStarted(eq(runId),anyString(),eq(false))).thenReturn("{}");
        CountDownLatch entered=new CountDownLatch(4);
        AtomicInteger active=new AtomicInteger();
        AtomicInteger maxActive=new AtomicInteger();
        when(ai.analyzeAdversarialBrief(any(AdversarialBriefAiRequestDTO.class))).thenAnswer(call -> {
            var request=call.getArgument(0,AdversarialBriefAiRequestDTO.class);
            entered.countDown();
            int now=active.incrementAndGet(); maxActive.accumulateAndGet(now,Math::max);
            boolean allStarted=entered.await(2,TimeUnit.SECONDS);
            active.decrementAndGet();
            if(!allStarted) throw new IllegalStateException("Analysts were serialized");
            if("SECURITY".equals(request.analyst())) throw new IllegalStateException("simulated analyst failure");
            return new AdversarialAiResponseDTO(List.of());
        });
        var worker=new AdversarialRunWorker(state,ai,new AdversarialIntegrityService(),new ObjectMapper(),correlation);

        worker.execute(runId);

        assertEquals(0,entered.getCount());
        assertTrue(maxActive.get()>1);
        verify(state).failAnalyst(runId,"SECURITY","Analyst execution failed; retry is available.");
        verify(state,times(3)).completeAnalyst(eq(runId),anyString(),anyList(),anyList());
        verify(state).finalizeRun(runId);
        verify(correlation).correlate(runId);
    }

    @Test
    void timeoutFailsOnlyTheAffectedAnalystAndPreservesOtherCompletions() {
        UUID runId = UUID.randomUUID();
        var state = mock(AdversarialRunStateService.class);
        var ai = mock(AiServiceClient.class);
        var correlation = mock(AdversarialFindingCorrelationService.class);
        when(state.markRunning(runId)).thenReturn("{}");
        when(state.analystStarted(eq(runId), anyString(), eq(false))).thenReturn("{}");
        when(ai.analyzeAdversarialBrief(any(AdversarialBriefAiRequestDTO.class))).thenAnswer(call -> {
            var request = call.getArgument(0, AdversarialBriefAiRequestDTO.class);
            if ("SECURITY".equals(request.analyst())) throw new ResourceAccessException("Read timed out");
            return new AdversarialAiResponseDTO(List.of());
        });
        var worker = new AdversarialRunWorker(state, ai, new AdversarialIntegrityService(),
                new ObjectMapper(), correlation);

        worker.execute(runId);

        verify(state).failAnalyst(runId, "SECURITY", "Analyst execution failed; retry is available.");
        verify(state, times(3)).completeAnalyst(eq(runId), anyString(), anyList(), anyList());
        verify(state).finalizeRun(runId);
        verify(correlation).correlate(runId);
    }

    @Test
    void malformedAiResponseFailsRatherThanCompletingWithNoFindings() {
        UUID runId = UUID.randomUUID();
        var state = mock(AdversarialRunStateService.class);
        var ai = mock(AiServiceClient.class);
        var correlation = mock(AdversarialFindingCorrelationService.class);
        when(state.markRunning(runId)).thenReturn("{}");
        when(state.analystStarted(eq(runId), anyString(), eq(false))).thenReturn("{}");
        when(ai.analyzeAdversarialBrief(any(AdversarialBriefAiRequestDTO.class)))
                .thenReturn(new AdversarialAiResponseDTO(null));
        var worker = new AdversarialRunWorker(state, ai, new AdversarialIntegrityService(),
                new ObjectMapper(), correlation);

        worker.execute(runId);

        verify(state, times(4)).failAnalyst(eq(runId), anyString(), anyString());
        verify(state, never()).completeAnalyst(any(), anyString(), anyList(), anyList());
        verify(state).finalizeRun(runId);
        verify(correlation).correlate(runId);
    }
}
