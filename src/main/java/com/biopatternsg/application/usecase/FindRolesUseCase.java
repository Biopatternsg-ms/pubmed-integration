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
import com.biopatternsg.domain.model.FindRolesCommand;
import com.biopatternsg.domain.model.KbConfig;
import com.biopatternsg.domain.model.KbEvent;
import com.biopatternsg.domain.model.PipelineStepUpdate;
import com.biopatternsg.domain.model.PipelineSteps;
import com.biopatternsg.domain.model.RestrictionLevel;
import com.biopatternsg.domain.model.RoleEvaluationSummary;
import com.biopatternsg.domain.model.Status;
import com.biopatternsg.domain.ports.in.FindRoles;
import com.biopatternsg.domain.ports.out.external_repositories.ConfigAndControlRepository;
import com.biopatternsg.domain.ports.out.external_repositories.OntologiesRepository;
import com.biopatternsg.domain.ports.out.repositories.AlignedResultRepository;
import com.biopatternsg.domain.ports.out.repositories.KbConfigRepository;
import com.biopatternsg.domain.ports.out.repositories.KbEventRepository;
import com.biopatternsg.domain.ports.out.repositories.KbObjectRepository;
import com.biopatternsg.domain.util.LogSanitizer;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Slf4j
@ApplicationScoped
@RequiredArgsConstructor
public class FindRolesUseCase implements FindRoles {

    private final KbConfigRepository kbConfigRepository;
    private final AlignedResultRepository alignedResultRepository;
    private final KbEventRepository kbEventRepository;
    private final KbObjectRepository kbObjectRepository;
    private final OntologiesRepository ontologiesRepository;
    private final ConfigAndControlRepository configAndControlRepository;

    @Override
    public void execute(FindRolesCommand command) {
        if (command == null || command.pipelineId() == null || command.pipelineId().isBlank()) {
            throw new IllegalArgumentException("pipelineId must not be null or blank");
        }
        String pipelineId = command.pipelineId().trim();
        String userId = (command.userId() != null && !command.userId().isBlank())
                ? command.userId().trim()
                : "system";

        log.info("Starting FIND_ROLES step execution for pipelineId=[{}]", LogSanitizer.sanitize(pipelineId));

        try {
            Optional<KbConfig> configOpt = kbConfigRepository.findByPipelineId(pipelineId);
            if (configOpt.isEmpty()) {
                log.error("KB configuration not found for pipelineId=[{}]", LogSanitizer.sanitize(pipelineId));
                reportFailure(pipelineId, userId, "KB configuration not found for pipeline " + pipelineId);
                return;
            }

            RestrictionLevel restrictionLevel = configOpt.get().restrictionLevel();
            List<String> alignedObjects = resolveAlignedObjects(pipelineId, command.alignedObjects(), restrictionLevel);

            if (restrictionLevel == RestrictionLevel.VERY_RESTRICTED) {
                processVeryRestricted(pipelineId, alignedObjects, userId);
            } else if (restrictionLevel == RestrictionLevel.RESTRICTED) {
                processRestricted(pipelineId, alignedObjects, userId);
            } else {
                processUnrestricted(pipelineId, userId);
            }
        } catch (Throwable t) {
            log.error("Error executing FindRolesUseCase for pipelineId=[{}]: {}",
                    LogSanitizer.sanitize(pipelineId), LogSanitizer.sanitize(t.getMessage()), t);
            String errorMsg = t.getMessage() != null ? t.getMessage() : "Unexpected error during role discovery";
            safeReportFailure(pipelineId, userId, errorMsg);
        }
    }

    private List<String> resolveAlignedObjects(
            String pipelineId,
            List<String> requestedAligned,
            RestrictionLevel level) {
        if (level == RestrictionLevel.UNRESTRICTED) {
            return Collections.emptyList();
        }
        if (requestedAligned != null && !requestedAligned.isEmpty()) {
            return requestedAligned;
        }
        return alignedResultRepository.findByPipelineId(pipelineId)
                .map(AlignedResultSummary::aligned)
                .orElse(Collections.emptyList());
    }

    private void processVeryRestricted(String pipelineId, List<String> alignedObjects, String userId) {
        List<String> distinctSymbols = sanitizeSymbols(alignedObjects);
        RoleEvaluationSummary evalResult = evaluateRolesForSymbols(distinctSymbols);
        kbObjectRepository.saveDiscoveredRoles(pipelineId, evalResult.rolesBySymbol());

        Map<String, String> metrics = buildCompletedMetrics(
                RestrictionLevel.VERY_RESTRICTED, 0, distinctSymbols.size(), evalResult);
        reportSuccess(pipelineId, userId, metrics);
    }

    private void processRestricted(String pipelineId, List<String> alignedObjects, String userId) {
        List<String> baseSymbols = sanitizeSymbols(alignedObjects);
        Map<String, String> canonicalSymbols = new LinkedHashMap<>();
        for (String base : baseSymbols) {
            canonicalSymbols.put(base.toUpperCase(), base);
        }
        Set<String> coOccurringSymbols = new LinkedHashSet<>();

        for (String baseSymbol : baseSymbols) {
            collectCoOccurringSymbols(pipelineId, baseSymbol, canonicalSymbols, coOccurringSymbols);
        }

        List<String> distinctSymbols = new ArrayList<>(canonicalSymbols.values());
        RoleEvaluationSummary evalResult = evaluateRolesForSymbols(distinctSymbols);
        kbObjectRepository.saveDiscoveredRoles(pipelineId, evalResult.rolesBySymbol());

        Map<String, String> metrics = buildCompletedMetrics(
                RestrictionLevel.RESTRICTED, coOccurringSymbols.size(), distinctSymbols.size(), evalResult);
        reportSuccess(pipelineId, userId, metrics);
    }

    private void processUnrestricted(String pipelineId, String userId) {
        List<KbEvent> events = kbEventRepository.findByPipelineId(pipelineId);
        Map<String, String> canonicalSymbols = new LinkedHashMap<>();
        if (events != null) {
            for (KbEvent event : events) {
                addSymbolIfPresent(event.first(), canonicalSymbols);
                addSymbolIfPresent(event.second(), canonicalSymbols);
            }
        }

        List<String> distinctSymbols = new ArrayList<>(canonicalSymbols.values());
        RoleEvaluationSummary evalResult = evaluateRolesForSymbols(distinctSymbols);
        kbObjectRepository.saveDiscoveredRoles(pipelineId, evalResult.rolesBySymbol());

        Map<String, String> metrics = buildCompletedMetrics(
                RestrictionLevel.UNRESTRICTED, 0, distinctSymbols.size(), evalResult);
        reportSuccess(pipelineId, userId, metrics);
    }

    private void collectCoOccurringSymbols(
            String pipelineId,
            String baseSymbol,
            Map<String, String> canonicalSymbols,
            Set<String> coOccurringSymbols) {
        List<KbEvent> events = kbEventRepository.findByPipelineIdAndTerm(pipelineId, baseSymbol);
        if (events == null || events.isEmpty()) {
            return;
        }
        for (KbEvent event : events) {
            addCoOccurringEndpoint(event.first(), baseSymbol, canonicalSymbols, coOccurringSymbols);
            addCoOccurringEndpoint(event.second(), baseSymbol, canonicalSymbols, coOccurringSymbols);
        }
    }

    private static void addCoOccurringEndpoint(
            String endpoint,
            String baseSymbol,
            Map<String, String> canonicalSymbols,
            Set<String> coOccurringSymbols) {
        if (endpoint == null || endpoint.isBlank()) {
            return;
        }
        String trimmed = endpoint.trim();
        if (trimmed.equalsIgnoreCase(baseSymbol)) {
            return;
        }
        String upper = trimmed.toUpperCase();
        if (!canonicalSymbols.containsKey(upper)) {
            canonicalSymbols.put(upper, trimmed);
            coOccurringSymbols.add(trimmed);
        }
    }

    private static void addSymbolIfPresent(String rawSymbol, Map<String, String> canonicalSymbols) {
        if (rawSymbol == null || rawSymbol.isBlank()) {
            return;
        }
        String trimmed = rawSymbol.trim();
        canonicalSymbols.putIfAbsent(trimmed.toUpperCase(), trimmed);
    }

    private static List<String> sanitizeSymbols(List<String> symbols) {
        if (symbols == null || symbols.isEmpty()) {
            return Collections.emptyList();
        }
        return symbols.stream()
                .filter(s -> s != null && !s.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
    }

    private RoleEvaluationSummary evaluateRolesForSymbols(List<String> symbols) {
        Map<String, List<String>> roles = new LinkedHashMap<>();
        Map<String, Map<String, Boolean>> localMeshCache = new LinkedHashMap<>();
        int foundMeshIds = 0;
        int entitiesWithRoles = 0;

        for (String symbol : symbols) {
            Optional<String> meshIdOpt = ontologiesRepository.searchMeshId(List.of(symbol));
            if (meshIdOpt.isEmpty()) {
                roles.put(symbol, Collections.emptyList());
                continue;
            }
            String meshId = meshIdOpt.get();
            foundMeshIds++;

            Map<String, Boolean> categories = localMeshCache.computeIfAbsent(
                    meshId, ontologiesRepository::checkAllTypes);
            List<String> activeRoles = extractActiveRoles(categories);
            roles.put(symbol, activeRoles);
            if (!activeRoles.isEmpty()) {
                entitiesWithRoles++;
            }
        }

        return new RoleEvaluationSummary(roles, foundMeshIds, entitiesWithRoles);
    }

    private static List<String> extractActiveRoles(Map<String, Boolean> categories) {
        if (categories == null || categories.isEmpty()) {
            return Collections.emptyList();
        }
        return categories.entrySet().stream()
                .filter(entry -> Boolean.TRUE.equals(entry.getValue()))
                .map(Map.Entry::getKey)
                .sorted()
                .toList();
    }

    private static Map<String, String> buildCompletedMetrics(
            RestrictionLevel level,
            int coOccurringFound,
            int totalEvaluated,
            RoleEvaluationSummary evalResult) {
        Map<String, String> metrics = new LinkedHashMap<>();
        metrics.put("Restriction Level", level.name());
        metrics.put("Co-occurring Objects Found", String.valueOf(coOccurringFound));
        metrics.put("Total Evaluated Objects", String.valueOf(totalEvaluated));
        metrics.put("Roles Identified", String.valueOf(evalResult.entitiesWithActiveRoles()));
        metrics.put("MeSH IDs Found", String.valueOf(evalResult.foundMeshIds()));
        metrics.put("Status", "Biological roles identified successfully");
        return metrics;
    }

    private void reportSuccess(String pipelineId, String userId, Map<String, String> metrics) {
        configAndControlRepository.updateStep(new PipelineStepUpdate(
                pipelineId,
                PipelineSteps.FIND_ROLES,
                Status.COMPLETED,
                userId,
                metrics
        ));
    }

    private void reportFailure(String pipelineId, String userId, String errorMessage) {
        configAndControlRepository.updateStep(new PipelineStepUpdate(
                pipelineId,
                PipelineSteps.FIND_ROLES,
                Status.FAILED,
                userId,
                Map.of("error", errorMessage)
        ));
    }

    private void safeReportFailure(String pipelineId, String userId, String errorMessage) {
        try {
            reportFailure(pipelineId, userId, errorMessage);
        } catch (Throwable ex) {
            log.warn("Failed updating step FIND_ROLES to FAILED in config-and-control: {}",
                    LogSanitizer.sanitize(ex.getMessage()));
        }
    }
}
