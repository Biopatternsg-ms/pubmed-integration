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

import com.biopatternsg.domain.model.AlignedResultSummary;
import com.biopatternsg.domain.model.KbConfig;
import com.biopatternsg.domain.model.KbEvent;
import com.biopatternsg.domain.model.KbObject;
import com.biopatternsg.domain.model.RestrictionLevel;
import com.biopatternsg.domain.ports.in.GetBiologicalObjects;
import com.biopatternsg.domain.ports.out.repositories.AlignedResultRepository;
import com.biopatternsg.domain.ports.out.repositories.KbConfigRepository;
import com.biopatternsg.domain.ports.out.repositories.KbEventRepository;
import com.biopatternsg.domain.ports.out.repositories.KbObjectRepository;
import com.biopatternsg.domain.util.LogSanitizer;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;

@Slf4j
@ApplicationScoped
@RequiredArgsConstructor
public class GetBiologicalObjectsUseCase implements GetBiologicalObjects {

    private final KbConfigRepository kbConfigRepository;
    private final KbObjectRepository kbObjectRepository;
    private final AlignedResultRepository alignedResultRepository;
    private final KbEventRepository kbEventRepository;

    @Override
    public List<KbObject> execute(String pipelineId) {
        if (pipelineId == null || pipelineId.isBlank()) {
            throw new IllegalArgumentException("pipelineId must not be null or blank");
        }
        String cleanId = pipelineId.trim();
        log.info("Retrieving biological objects with roles for pipelineId=[{}]", LogSanitizer.sanitize(cleanId));

        KbConfig config = kbConfigRepository.findByPipelineId(cleanId)
                .orElseThrow(() -> new NoSuchElementException("KB configuration not found for pipelineId: " + cleanId));

        RestrictionLevel restrictionLevel = config.restrictionLevel();
        if (restrictionLevel == null) {
            List<KbObject> objects = kbObjectRepository.findAllByPipelineId(cleanId);
            if (objects == null || objects.isEmpty()) {
                throw new NoSuchElementException("Biological objects not found for pipelineId: " + cleanId);
            }
            return objects;
        }

        Set<String> allowedSymbols = resolveAllowedSymbols(cleanId, restrictionLevel);
        if (allowedSymbols.isEmpty()) {
            return Collections.emptyList();
        }

        return kbObjectRepository.findByPipelineIdAndNames(cleanId, allowedSymbols);
    }

    private Set<String> resolveAllowedSymbols(String pipelineId, RestrictionLevel restrictionLevel) {
        Set<String> allowed = new LinkedHashSet<>();
        if (restrictionLevel == RestrictionLevel.UNRESTRICTED) {
            List<KbEvent> events = kbEventRepository.findByPipelineId(pipelineId);
            addEventEndpoints(events, allowed);
            return allowed;
        }

        List<String> alignedObjects = alignedResultRepository.findByPipelineId(pipelineId)
                .map(AlignedResultSummary::aligned)
                .orElse(Collections.emptyList());

        Set<String> distinctAligned = new LinkedHashSet<>();
        for (String symbol : alignedObjects) {
            addSymbolVariants(symbol, allowed);
            if (symbol != null && !symbol.isBlank()) {
                distinctAligned.add(symbol.trim());
            }
        }

        if (restrictionLevel == RestrictionLevel.RESTRICTED) {
            for (String baseSymbol : distinctAligned) {
                List<KbEvent> events = kbEventRepository.findByPipelineIdAndTerm(pipelineId, baseSymbol);
                addEventEndpoints(events, allowed);
            }
        }

        return allowed;
    }

    private static void addEventEndpoints(List<KbEvent> events, Set<String> target) {
        if (events == null || events.isEmpty()) {
            return;
        }
        for (KbEvent event : events) {
            if (event == null) {
                continue;
            }
            addSymbolVariants(event.first(), target);
            addSymbolVariants(event.second(), target);
        }
    }

    private static void addSymbolVariants(String symbol, Set<String> target) {
        if (symbol == null || symbol.isBlank()) {
            return;
        }
        String trimmed = symbol.trim();
        target.add(trimmed);
        target.add(trimmed.toUpperCase());
    }
}
