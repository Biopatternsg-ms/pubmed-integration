/*
 * Copyright © 2026 biopatternsg (biopatternsg@gmail.com)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.biopatternsg.application.usecase;

import com.biopatternsg.application.services.BiologicalObjectsService;
import com.biopatternsg.domain.model.KbEvent;
import com.biopatternsg.domain.model.PipelineStepUpdate;
import com.biopatternsg.domain.model.PubtatorResult;
import com.biopatternsg.domain.model.PipelineSteps;
import com.biopatternsg.domain.model.Status;
import com.biopatternsg.domain.ports.in.GenerateKbForPipeline;
import com.biopatternsg.domain.ports.out.external_repositories.ConfigAndControlRepository;
import com.biopatternsg.domain.ports.out.repositories.KbEventRepository;
import com.biopatternsg.domain.ports.out.repositories.KbObjectRepository;
import com.biopatternsg.domain.ports.out.repositories.PubmedResultRepository;
import com.biopatternsg.domain.ports.out.repositories.PubtatorPmidReaderRepository;
import com.biopatternsg.domain.ports.out.repositories.PubtatorResultRepository;
import com.biopatternsg.domain.ports.out.external_repositories.BuildKnowledgeBaseRepoWeb;
import com.biopatternsg.domain.ports.out.external_repositories.GenerateKbResult;
import com.biopatternsg.domain.util.LogSanitizer;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
@ApplicationScoped
public class GenerateKbForPipelineUseCase implements GenerateKbForPipeline {

    private final PubtatorPmidReaderRepository pubtatorPmidReaderRepository;
    private final PubtatorResultRepository pubtatorResultRepository;
    private final BuildKnowledgeBaseRepoWeb buildKnowledgeBaseRepoWeb;
    private final KbEventRepository kbEventRepository;
    private final ConfigAndControlRepository configAndControlRepository;
    private final KbObjectRepository kbObjectRepository;
    private final PubmedResultRepository pubmedResultRepository;
    private final BiologicalObjectsService biologicalObjectsService;

    @Inject
    public GenerateKbForPipelineUseCase(
            PubtatorPmidReaderRepository pubtatorPmidReaderRepository,
            PubtatorResultRepository pubtatorResultRepository,
            BuildKnowledgeBaseRepoWeb buildKnowledgeBaseRepoWeb,
            KbEventRepository kbEventRepository,
            ConfigAndControlRepository configAndControlRepository,
            KbObjectRepository kbObjectRepository,
            PubmedResultRepository pubmedResultRepository,
            BiologicalObjectsService biologicalObjectsService
    ) {
        this.pubtatorPmidReaderRepository = pubtatorPmidReaderRepository;
        this.pubtatorResultRepository = pubtatorResultRepository;
        this.buildKnowledgeBaseRepoWeb = buildKnowledgeBaseRepoWeb;
        this.kbEventRepository = kbEventRepository;
        this.configAndControlRepository = configAndControlRepository;
        this.kbObjectRepository = kbObjectRepository;
        this.pubmedResultRepository = pubmedResultRepository;
        this.biologicalObjectsService = biologicalObjectsService;
    }

    @Override
    public void execute(String pipelineId, String userId) {
        log.info("Starting knowledge base generation pipeline for pipelineId=[{}]", LogSanitizer.sanitize(pipelineId));

        try {
            List<String> rawPmids = pubtatorPmidReaderRepository.findPubmedIdsByPipelineId(pipelineId);
            List<String> allPmids = rawPmids.stream()
                    .filter(pmid -> pmid != null && pmid.trim().matches("\\d+"))
                    .distinct()
                    .toList();

            log.info("Found [{}] unique numeric PMIDs to process for pipelineId=[{}]", allPmids.size(), LogSanitizer.sanitize(pipelineId));

            if (allPmids.isEmpty()) {
                log.warn("No valid numeric PMIDs found for pipelineId=[{}]. Aborting KB generation.", LogSanitizer.sanitize(pipelineId));
                configAndControlRepository.updateStep(PipelineStepUpdate.of(
                        pipelineId, PipelineSteps.BUILD_KNOWLEDGE_BASE, Status.COMPLETED, userId));
                return;
            }

            // 2. Procesar cada PMID en paralelo — operación I/O bound (HTTP + MongoDB)
            AtomicInteger successCount  = new AtomicInteger();
            AtomicInteger notFoundCount = new AtomicInteger();
            AtomicInteger errorCount    = new AtomicInteger();

            allPmids.parallelStream().forEach(pmid ->
                    processPmid(pipelineId, pmid, successCount, notFoundCount, errorCount));

            log.info("Finished knowledge base generation pipeline for pipelineId=[{}]. Results: Success=[{}], NotFound=[{}], Errors=[{}]",
                    LogSanitizer.sanitize(pipelineId), successCount.get(), notFoundCount.get(), errorCount.get());

            pubmedResultRepository.deleteByPipelineId(pipelineId);
            log.info("Successfully deleted processed pubmed_results for pipelineId=[{}]", LogSanitizer.sanitize(pipelineId));

            java.util.Map<String, String> metrics = java.util.Map.of(
                    "kbEventsGenerated", String.valueOf(successCount.get()),
                    "pmidsProcessed", String.valueOf(allPmids.size()),
                    "pmidsWithErrors", String.valueOf(errorCount.get())
            );

            configAndControlRepository.updateStep(PipelineStepUpdate.withMetrics(
                    pipelineId, PipelineSteps.BUILD_KNOWLEDGE_BASE, Status.COMPLETED, userId, metrics));
        } catch (Exception e) {
            log.error("Fatal error during KB generation for pipelineId=[{}]", LogSanitizer.sanitize(pipelineId), e);
            configAndControlRepository.updateStep(PipelineStepUpdate.of(
                    pipelineId, PipelineSteps.BUILD_KNOWLEDGE_BASE, Status.FAILED, userId));
        }
    }

    private void processPmid(
            String pipelineId,
            String pmid,
            AtomicInteger successCount,
            AtomicInteger notFoundCount,
            AtomicInteger errorCount
    ) {
        try {
            PubtatorResult pubtatorResult = pubtatorResultRepository.findByPmid(pmid);
            if (pubtatorResult == null) {
                log.warn("PubtatorResult not found in DB for PMID=[{}]", LogSanitizer.sanitize(pmid));
                notFoundCount.incrementAndGet();
                return;
            }

            PubtatorResult.KnowledgeBase knowledgeBase = resolveKnowledgeBase(pipelineId, pmid, pubtatorResult);

            if (knowledgeBase.event() != null && !knowledgeBase.event().isEmpty()) {
                persistKbEvents(pipelineId, pmid, knowledgeBase.event());
            }

            if (knowledgeBase.objects() != null && !knowledgeBase.objects().isEmpty()) {
                kbObjectRepository.saveKbObjectItems(pipelineId, knowledgeBase.objects());
            }

            successCount.incrementAndGet();
        } catch (Exception e) {
            log.error("Error generating KB for PMID=[{}]: {}", LogSanitizer.sanitize(pmid), LogSanitizer.sanitize(e.getMessage()), e);
            errorCount.incrementAndGet();
        }
    }

    private PubtatorResult.KnowledgeBase resolveKnowledgeBase(
            String pipelineId,
            String pmid,
            PubtatorResult pubtatorResult
    ) {
        if (pubtatorResult.hasKnowledgeBase()) {
            log.debug("KnowledgeBase already exists in pubtator_results for PMID=[{}]. Skipping build-knowledge-base call.", LogSanitizer.sanitize(pmid));
            return pubtatorResult.knowledgeBase();
        }

        log.debug("Sending PMID=[{}] to build-knowledge-base endpoint", LogSanitizer.sanitize(pmid));
        GenerateKbResult kbResult = buildKnowledgeBaseRepoWeb.generateKnowledgeBase(pipelineId, pubtatorResult);
        log.info("KB response received for PMID=[{}]: events=[{}], synonyms=[{}], biotypes=[{}].",
                LogSanitizer.sanitize(pmid),
                kbResult.events() != null ? kbResult.events().size() : 0,
                kbResult.synonyms() != null ? kbResult.synonyms().size() : 0,
                kbResult.biotypes() != null ? kbResult.biotypes().size() : 0);

        PubtatorResult.KnowledgeBase knowledgeBase = PubtatorResult.KnowledgeBase.from(
                kbResult.events(),
                kbResult.synonyms(),
                kbResult.biotypes()
        );

        pubtatorResultRepository.updateKnowledgeBase(pmid, knowledgeBase);
        if (knowledgeBase.objects() != null && !knowledgeBase.objects().isEmpty()) {
            dispatchPubtatorBiologicalObjects(pmid, knowledgeBase.objects());
        }
        return knowledgeBase;
    }

    private void persistKbEvents(String pipelineId, String pmid, List<PubtatorResult.KbEventItem> kbEvents) {
        List<String> pubmedIds = List.of(pmid);
        for (var kbEvent : kbEvents) {
            try {
                kbEventRepository.upsert(new KbEvent(
                        pipelineId,
                        kbEvent.first(),
                        kbEvent.relation(),
                        kbEvent.second(),
                        pubmedIds
                ));
            } catch (Exception e) {
                log.error("Error persisting KbEvent [{}, [{},{},{}]]: {}",
                        LogSanitizer.sanitize(pipelineId),
                        LogSanitizer.sanitize(kbEvent.first()),
                        LogSanitizer.sanitize(kbEvent.relation()),
                        LogSanitizer.sanitize(kbEvent.second()),
                        LogSanitizer.sanitize(e.getMessage()), e);
            }
        }
    }

    private void dispatchPubtatorBiologicalObjects(String pmid, List<PubtatorResult.KbObjectItem> objects) {
        try {
            biologicalObjectsService.upsertPubtatorObjects(objects);
        } catch (Exception e) {
            log.error("Error dispatching PubTator biological objects for PMID=[{}]: {}",
                    LogSanitizer.sanitize(pmid), LogSanitizer.sanitize(e.getMessage()), e);
        }
    }
}
