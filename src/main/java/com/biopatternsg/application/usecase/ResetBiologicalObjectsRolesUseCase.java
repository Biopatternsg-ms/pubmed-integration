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

import com.biopatternsg.domain.model.KbObject;
import com.biopatternsg.domain.ports.in.ResetBiologicalObjectsRoles;
import com.biopatternsg.domain.ports.out.repositories.KbConfigRepository;
import com.biopatternsg.domain.ports.out.repositories.KbObjectRepository;
import com.biopatternsg.domain.util.LogSanitizer;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.NoSuchElementException;

@Slf4j
@ApplicationScoped
@RequiredArgsConstructor
public class ResetBiologicalObjectsRolesUseCase implements ResetBiologicalObjectsRoles {

    private final KbConfigRepository kbConfigRepository;
    private final KbObjectRepository kbObjectRepository;

    @Override
    public void execute(String pipelineId) {
        if (pipelineId == null || pipelineId.isBlank()) {
            throw new IllegalArgumentException("pipelineId must not be null or blank");
        }
        String cleanId = pipelineId.trim();
        log.info("Resetting biological object confirmedRoles for pipelineId=[{}]", LogSanitizer.sanitize(cleanId));

        if (kbConfigRepository.findByPipelineId(cleanId).isEmpty()) {
            throw new NoSuchElementException("KB configuration not found for pipelineId: " + cleanId);
        }

        List<KbObject> objects = kbObjectRepository.findAllByPipelineId(cleanId);
        if (objects == null || objects.isEmpty()) {
            throw new NoSuchElementException("Biological objects not found for pipelineId: " + cleanId);
        }

        kbObjectRepository.resetConfirmedRoles(cleanId);
    }
}
