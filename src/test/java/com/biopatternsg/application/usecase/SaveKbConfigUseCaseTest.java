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
import com.biopatternsg.domain.ports.out.external_repositories.ConfigAndControlRepository;
import com.biopatternsg.domain.ports.out.repositories.KbConfigRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SaveKbConfigUseCaseTest {

    @Mock
    private KbConfigRepository kbConfigRepository;

    @Mock
    private ConfigAndControlRepository configAndControlRepository;

    private SaveKbConfigUseCase useCase;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        useCase = new SaveKbConfigUseCase(kbConfigRepository, configAndControlRepository);
    }

    @Test
    void execute_createsConfigAndNotifiesConfigAndControl() {
        Instant now = Instant.now();
        KbConfig saved = new KbConfig("cfg-1", "pipe-1", RestrictionLevel.RESTRICTED, "user-1", now, now);
        when(kbConfigRepository.upsert(any())).thenReturn(new KbConfigSaveResult(saved, true));

        KbConfigSaveResult result = useCase.execute(new SaveKbConfigCommand("pipe-1", "RESTRICTED", "user-1"));

        assertTrue(result.created());
        assertEquals(RestrictionLevel.RESTRICTED, result.config().restrictionLevel());

        ArgumentCaptor<PipelineStepUpdate> stepCaptor = ArgumentCaptor.forClass(PipelineStepUpdate.class);
        verify(configAndControlRepository).updateStep(stepCaptor.capture());
        PipelineStepUpdate update = stepCaptor.getValue();
        assertEquals("pipe-1", update.pipelineId());
        assertEquals(PipelineSteps.CONFIGURE_KNOWLEDGE_BASE, update.step());
        assertEquals(Status.COMPLETED, update.status());
        assertEquals("user-1", update.userId());
        assertEquals(Map.of("Restriction Level", "RESTRICTED"), update.metrics());
    }

    @Test
    void execute_updatesExistingConfigIdempotently() {
        Instant now = Instant.now();
        KbConfig updated = new KbConfig("cfg-1", "pipe-1", RestrictionLevel.VERY_RESTRICTED, "user-1", now, now);
        when(kbConfigRepository.upsert(any())).thenReturn(new KbConfigSaveResult(updated, false));

        KbConfigSaveResult result = useCase.execute(new SaveKbConfigCommand("pipe-1", "very_restricted", "user-1"));

        assertFalse(result.created());
        assertEquals(RestrictionLevel.VERY_RESTRICTED, result.config().restrictionLevel());
        verify(configAndControlRepository).updateStep(any());
    }

    @Test
    void execute_throwsOnUnsupportedRestrictionLevel() {
        assertThrows(IllegalArgumentException.class,
                () -> useCase.execute(new SaveKbConfigCommand("pipe-1", "UNRESTRICTED", "user-1")));
        verifyNoInteractions(kbConfigRepository, configAndControlRepository);
    }

    @Test
    void execute_throwsOnBlankPipelineIdOrUserId() {
        assertThrows(IllegalArgumentException.class,
                () -> useCase.execute(new SaveKbConfigCommand(" ", "RESTRICTED", "user-1")));
        assertThrows(IllegalArgumentException.class,
                () -> useCase.execute(new SaveKbConfigCommand("pipe-1", "RESTRICTED", "")));
        verifyNoInteractions(kbConfigRepository, configAndControlRepository);
    }
}
