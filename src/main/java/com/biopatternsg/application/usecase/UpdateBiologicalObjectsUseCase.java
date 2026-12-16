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

import com.biopatternsg.domain.model.PipelineStepUpdate;
import com.biopatternsg.domain.model.PipelineSteps;
import com.biopatternsg.domain.model.Status;
import com.biopatternsg.domain.model.UpdateBiologicalObjectsCommand;
import com.biopatternsg.domain.ports.in.UpdateBiologicalObjects;
import com.biopatternsg.domain.ports.out.external_repositories.ConfigAndControlRepository;
import com.biopatternsg.domain.ports.out.repositories.KbObjectRepository;
import com.biopatternsg.domain.util.LogSanitizer;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Slf4j
@ApplicationScoped
@RequiredArgsConstructor
public class UpdateBiologicalObjectsUseCase implements UpdateBiologicalObjects {

    private final KbObjectRepository kbObjectRepository;
    private final ConfigAndControlRepository configAndControlRepository;

    @Override
    public void execute(UpdateBiologicalObjectsCommand command) {
        if (command == null || command.pipelineId() == null || command.pipelineId().isBlank() || command.roles() == null) {
            throw new IllegalArgumentException("pipelineId and roles map must not be null or blank");
        }
        String pipelineId = command.pipelineId().trim();
        String userId = (command.userId() != null && !command.userId().isBlank())
                ? command.userId().trim()
                : "system";
        Map<String, List<String>> roles = command.roles();

        log.info("Executing UPDATE_BIOLOGICAL_OBJECTS for pipelineId=[{}], total objects={}",
                LogSanitizer.sanitize(pipelineId), roles.size());

        try {
            kbObjectRepository.updateConfirmedRoles(pipelineId, roles);

            Map<String, String> metrics = buildMetrics(roles);
            configAndControlRepository.updateStep(new PipelineStepUpdate(
                    pipelineId,
                    PipelineSteps.UPDATE_BIOLOGICAL_OBJECTS,
                    Status.COMPLETED,
                    userId,
                    metrics
            ));
        } catch (Throwable t) {
            log.error("Error executing UpdateBiologicalObjectsUseCase for pipelineId=[{}]: {}",
                    LogSanitizer.sanitize(pipelineId), LogSanitizer.sanitize(t.getMessage()), t);
            safeReportFailure(pipelineId, userId, t.getMessage());
        }
    }

    private static Map<String, String> buildMetrics(Map<String, List<String>> roles) {
        int totalObjects = roles.size();
        long objectsWithRoles = roles.values().stream()
                .filter(r -> r != null && !r.isEmpty())
                .count();
        long totalRolesAssigned = roles.values().stream()
                .filter(Objects::nonNull)
                .mapToInt(List::size)
                .sum();

        Map<String, String> metrics = new LinkedHashMap<>();
        metrics.put("totalBiologicalObjects", String.valueOf(totalObjects));
        metrics.put("objectsWithRoles", String.valueOf(objectsWithRoles));
        metrics.put("totalRolesAssigned", String.valueOf(totalRolesAssigned));
        metrics.put("statusMessage", "Biological objects and roles confirmed by user");
        return metrics;
    }

    private void safeReportFailure(String pipelineId, String userId, String message) {
        try {
            String errorMsg = message != null ? message : "Unknown error updating biological objects";
            configAndControlRepository.updateStep(new PipelineStepUpdate(
                    pipelineId,
                    PipelineSteps.UPDATE_BIOLOGICAL_OBJECTS,
                    Status.FAILED,
                    userId,
                    Map.of("error", errorMsg)
            ));
        } catch (Throwable ex) {
            log.warn("Failed updating step UPDATE_BIOLOGICAL_OBJECTS to FAILED: {}",
                    LogSanitizer.sanitize(ex.getMessage()));
        }
    }
}
