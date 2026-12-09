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

import com.biopatternsg.domain.model.KbConfig;
import com.biopatternsg.domain.model.KbConfigSaveResult;
import com.biopatternsg.domain.model.PipelineStepUpdate;
import com.biopatternsg.domain.model.PipelineSteps;
import com.biopatternsg.domain.model.RestrictionLevel;
import com.biopatternsg.domain.model.SaveKbConfigCommand;
import com.biopatternsg.domain.model.Status;
import com.biopatternsg.domain.ports.in.SaveKbConfig;
import com.biopatternsg.domain.ports.out.external_repositories.ConfigAndControlRepository;
import com.biopatternsg.domain.ports.out.repositories.KbConfigRepository;
import com.biopatternsg.domain.util.LogSanitizer;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;

@Slf4j
@ApplicationScoped
@RequiredArgsConstructor
public class SaveKbConfigUseCase implements SaveKbConfig {

    private final KbConfigRepository kbConfigRepository;
    private final ConfigAndControlRepository configAndControlRepository;

    @Override
    public KbConfigSaveResult execute(SaveKbConfigCommand command) {
        if (command == null || command.pipelineId() == null || command.pipelineId().isBlank()) {
            throw new IllegalArgumentException("pipelineId must not be null or blank");
        }
        if (command.userId() == null || command.userId().isBlank()) {
            throw new IllegalArgumentException("userId must not be null or blank");
        }

        RestrictionLevel level = parseSupportedRestrictionLevel(command.restrictionLevel());
        String pipelineId = command.pipelineId().trim();
        String userId = command.userId().trim();

        log.info("Saving KB config for pipelineId=[{}], restrictionLevel=[{}]",
                LogSanitizer.sanitize(pipelineId), level.name());

        KbConfig toSave = new KbConfig(null, pipelineId, level, userId, null, null);
        KbConfigSaveResult result = kbConfigRepository.upsert(toSave);

        configAndControlRepository.updateStep(new PipelineStepUpdate(
                pipelineId,
                PipelineSteps.CONFIGURE_KNOWLEDGE_BASE,
                Status.COMPLETED,
                userId,
                Map.of("Restriction Level", level.name())
        ));

        return result;
    }

    private static RestrictionLevel parseSupportedRestrictionLevel(String rawLevel) {
        if (rawLevel == null || rawLevel.isBlank()) {
            throw new IllegalArgumentException("restrictionLevel must not be null or blank");
        }
        String normalized = rawLevel.trim().toUpperCase();
        return switch (normalized) {
            case "RESTRICTED" -> RestrictionLevel.RESTRICTED;
            case "VERY_RESTRICTED" -> RestrictionLevel.VERY_RESTRICTED;
            default -> throw new IllegalArgumentException(
                    "Unsupported restrictionLevel: " + rawLevel + ". Allowed values: RESTRICTED, VERY_RESTRICTED");
        };
    }
}
