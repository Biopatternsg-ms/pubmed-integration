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
import com.biopatternsg.domain.model.KbObject;
import com.biopatternsg.domain.model.RestrictionLevel;
import com.biopatternsg.domain.ports.out.repositories.KbConfigRepository;
import com.biopatternsg.domain.ports.out.repositories.KbObjectRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ResetBiologicalObjectsRolesUseCaseTest {

    @Mock
    private KbConfigRepository kbConfigRepository;
    @Mock
    private KbObjectRepository kbObjectRepository;

    private ResetBiologicalObjectsRolesUseCase useCase;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        useCase = new ResetBiologicalObjectsRolesUseCase(kbConfigRepository, kbObjectRepository);
    }

    @Test
    void execute_resetsConfirmedRolesWhenConfigAndObjectsExist() {
        KbConfig config = new KbConfig("1", "pipe-1", RestrictionLevel.RESTRICTED, "u1", Instant.now(), Instant.now());
        KbObject obj = new KbObject("CYP7A1", List.of("CP7A"), List.of("GENE"), List.of("ENZYME"), List.of("CUSTOM"));
        when(kbConfigRepository.findByPipelineId("pipe-1")).thenReturn(Optional.of(config));
        when(kbObjectRepository.findAllByPipelineId("pipe-1")).thenReturn(List.of(obj));

        useCase.execute("pipe-1");

        verify(kbObjectRepository).resetConfirmedRoles("pipe-1");
    }

    @Test
    void execute_throwsNoSuchElementWhenConfigMissing() {
        when(kbConfigRepository.findByPipelineId("pipe-1")).thenReturn(Optional.empty());

        assertThrows(NoSuchElementException.class, () -> useCase.execute("pipe-1"));
    }

    @Test
    void execute_throwsIllegalArgumentWhenBlank() {
        assertThrows(IllegalArgumentException.class, () -> useCase.execute(" "));
    }
}
