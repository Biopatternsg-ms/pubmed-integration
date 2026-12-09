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
import com.biopatternsg.domain.model.Status;
import com.biopatternsg.domain.ports.out.external_repositories.ConfigAndControlRepository;
import com.biopatternsg.domain.ports.out.external_repositories.OntologiesRepository;
import com.biopatternsg.domain.ports.out.repositories.AlignedResultRepository;
import com.biopatternsg.domain.ports.out.repositories.KbConfigRepository;
import com.biopatternsg.domain.ports.out.repositories.KbEventRepository;
import com.biopatternsg.domain.ports.out.repositories.KbObjectRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class FindRolesUseCaseTest {

    @Mock
    private KbConfigRepository kbConfigRepository;
    @Mock
    private AlignedResultRepository alignedResultRepository;
    @Mock
    private KbEventRepository kbEventRepository;
    @Mock
    private KbObjectRepository kbObjectRepository;
    @Mock
    private OntologiesRepository ontologiesRepository;
    @Mock
    private ConfigAndControlRepository configAndControlRepository;

    private FindRolesUseCase useCase;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        useCase = new FindRolesUseCase(
                kbConfigRepository,
                alignedResultRepository,
                kbEventRepository,
                kbObjectRepository,
                ontologiesRepository,
                configAndControlRepository
        );
    }

    @Test
    void execute_veryRestricted_usesLocalAlignedObjectsWhenOmitted() {
        KbConfig config = new KbConfig("1", "pipe-1", RestrictionLevel.VERY_RESTRICTED, "u1", Instant.now(), Instant.now());
        when(kbConfigRepository.findByPipelineId("pipe-1")).thenReturn(Optional.of(config));
        when(alignedResultRepository.findByPipelineId("pipe-1"))
                .thenReturn(Optional.of(new AlignedResultSummary("pipe-1", List.of("CYP7A1"), List.of(), List.of())));
        when(ontologiesRepository.searchMeshId(List.of("CYP7A1"))).thenReturn(Optional.of("D0001"));
        when(ontologiesRepository.checkAllTypes("D0001")).thenReturn(Map.of("ENZYME", true, "RECEPTOR", false));

        useCase.execute(new FindRolesCommand("pipe-1", null, "u1"));

        verify(kbObjectRepository).saveDiscoveredRoles("pipe-1", Map.of("CYP7A1", List.of("ENZYME")));
        ArgumentCaptor<PipelineStepUpdate> stepCaptor = ArgumentCaptor.forClass(PipelineStepUpdate.class);
        verify(configAndControlRepository).updateStep(stepCaptor.capture());
        assertEquals(PipelineSteps.FIND_ROLES, stepCaptor.getValue().step());
        assertEquals(Status.COMPLETED, stepCaptor.getValue().status());
        assertEquals("VERY_RESTRICTED", stepCaptor.getValue().metrics().get("Restriction Level"));
        assertEquals("1", stepCaptor.getValue().metrics().get("MeSH IDs Found"));
    }

    @Test
    void execute_restricted_includesCoOccurringObjectsFromEvents() {
        KbConfig config = new KbConfig("1", "pipe-1", RestrictionLevel.RESTRICTED, "u1", Instant.now(), Instant.now());
        when(kbConfigRepository.findByPipelineId("pipe-1")).thenReturn(Optional.of(config));
        when(kbEventRepository.findByPipelineIdAndTerm("pipe-1", "FXR"))
                .thenReturn(List.of(new KbEvent("pipe-1", "FXR", "activates", "CYP7A1", List.of("123"))));
        when(ontologiesRepository.searchMeshId(List.of("FXR"))).thenReturn(Optional.of("D001"));
        when(ontologiesRepository.checkAllTypes("D001")).thenReturn(Map.of("RECEPTOR", true));
        when(ontologiesRepository.searchMeshId(List.of("CYP7A1"))).thenReturn(Optional.empty());

        useCase.execute(new FindRolesCommand("pipe-1", List.of("FXR"), "u1"));

        verify(kbObjectRepository).saveDiscoveredRoles(
                eq("pipe-1"),
                eq(Map.of("FXR", List.of("RECEPTOR"), "CYP7A1", List.of()))
        );
        ArgumentCaptor<PipelineStepUpdate> stepCaptor = ArgumentCaptor.forClass(PipelineStepUpdate.class);
        verify(configAndControlRepository).updateStep(stepCaptor.capture());
        assertEquals("1", stepCaptor.getValue().metrics().get("Co-occurring Objects Found"));
        assertEquals("2", stepCaptor.getValue().metrics().get("Total Evaluated Objects"));
    }

    @Test
    void execute_reportsFailedWhenKbConfigMissing() {
        when(kbConfigRepository.findByPipelineId("pipe-missing")).thenReturn(Optional.empty());

        useCase.execute(new FindRolesCommand("pipe-missing", List.of("TP53"), "u1"));

        verifyNoInteractions(kbObjectRepository, ontologiesRepository);
        ArgumentCaptor<PipelineStepUpdate> stepCaptor = ArgumentCaptor.forClass(PipelineStepUpdate.class);
        verify(configAndControlRepository).updateStep(stepCaptor.capture());
        assertEquals(PipelineSteps.FIND_ROLES, stepCaptor.getValue().step());
        assertEquals(Status.FAILED, stepCaptor.getValue().status());
    }

    @Test
    void execute_throwsWhenPipelineIdBlank() {
        assertThrows(IllegalArgumentException.class,
                () -> useCase.execute(new FindRolesCommand(" ", null, "u1")));
    }
}
