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
import com.biopatternsg.domain.ports.out.external_repositories.ConfigAndControlRepository;
import com.biopatternsg.domain.ports.out.repositories.KbObjectRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;

class UpdateBiologicalObjectsUseCaseTest {

    @Mock
    private KbObjectRepository kbObjectRepository;
    @Mock
    private ConfigAndControlRepository configAndControlRepository;

    private UpdateBiologicalObjectsUseCase useCase;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        useCase = new UpdateBiologicalObjectsUseCase(kbObjectRepository, configAndControlRepository);
    }

    @Test
    void execute_updatesConfirmedRolesAndReportsCompletedMetrics() {
        Map<String, List<String>> roles = Map.of(
                "CYP7A1", List.of("PROTEIN", "ENZYME"),
                "BILE ACID", List.of("LIGAND")
        );

        useCase.execute(new UpdateBiologicalObjectsCommand("pipe-1", roles, "user-1"));

        verify(kbObjectRepository).updateConfirmedRoles("pipe-1", roles);
        ArgumentCaptor<PipelineStepUpdate> stepCaptor = ArgumentCaptor.forClass(PipelineStepUpdate.class);
        verify(configAndControlRepository).updateStep(stepCaptor.capture());
        PipelineStepUpdate update = stepCaptor.getValue();
        assertEquals(PipelineSteps.UPDATE_BIOLOGICAL_OBJECTS, update.step());
        assertEquals(Status.COMPLETED, update.status());
        assertEquals("2", update.metrics().get("totalBiologicalObjects"));
        assertEquals("2", update.metrics().get("objectsWithRoles"));
        assertEquals("3", update.metrics().get("totalRolesAssigned"));
    }

    @Test
    void execute_throwsWhenCommandOrRolesNull() {
        assertThrows(IllegalArgumentException.class,
                () -> useCase.execute(new UpdateBiologicalObjectsCommand("pipe-1", null, "user-1")));
    }
}
