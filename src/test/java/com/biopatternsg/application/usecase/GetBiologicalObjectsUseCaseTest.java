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
import com.biopatternsg.domain.ports.out.repositories.AlignedResultRepository;
import com.biopatternsg.domain.ports.out.repositories.KbConfigRepository;
import com.biopatternsg.domain.ports.out.repositories.KbEventRepository;
import com.biopatternsg.domain.ports.out.repositories.KbObjectRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GetBiologicalObjectsUseCaseTest {

    @Mock
    private KbConfigRepository kbConfigRepository;
    @Mock
    private KbObjectRepository kbObjectRepository;
    @Mock
    private AlignedResultRepository alignedResultRepository;
    @Mock
    private KbEventRepository kbEventRepository;

    private GetBiologicalObjectsUseCase useCase;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        useCase = new GetBiologicalObjectsUseCase(
                kbConfigRepository,
                kbObjectRepository,
                alignedResultRepository,
                kbEventRepository
        );
    }

    @Test
    void execute_veryRestricted_queriesOnlyAlignedObjectsInMongo() {
        KbConfig config = new KbConfig("1", "pipe-1", RestrictionLevel.VERY_RESTRICTED, "u1", Instant.now(), Instant.now());
        KbObject aligned = new KbObject("CYP7A1", List.of("CP7A"), List.of("GENE"), List.of("ENZYME"), List.of("PROTEIN", "ENZYME"));
        Set<String> expectedNames = Set.of("cyp7a1", "CYP7A1");

        when(kbConfigRepository.findByPipelineId("pipe-1")).thenReturn(Optional.of(config));
        when(alignedResultRepository.findByPipelineId("pipe-1"))
                .thenReturn(Optional.of(new AlignedResultSummary("pipe-1", List.of("cyp7a1"), List.of(), List.of())));
        when(kbObjectRepository.findByPipelineIdAndNames("pipe-1", expectedNames)).thenReturn(List.of(aligned));

        List<KbObject> result = useCase.execute("pipe-1");

        assertEquals(1, result.size());
        assertEquals("CYP7A1", result.get(0).name());
        assertEquals(List.of("ENZYME"), result.get(0).meshRoles());
        assertEquals(List.of("PROTEIN", "ENZYME"), result.get(0).confirmedRoles());
        verify(kbObjectRepository, never()).findAllByPipelineId("pipe-1");
    }

    @Test
    void execute_restricted_queriesAlignedAndCoOccurringObjectsInMongo() {
        KbConfig config = new KbConfig("1", "pipe-1", RestrictionLevel.RESTRICTED, "u1", Instant.now(), Instant.now());
        KbObject aligned = new KbObject("CYP7A1", List.of("CP7A"), List.of("GENE"), List.of("ENZYME"), List.of("PROTEIN", "ENZYME"));
        KbObject coOccurring = new KbObject("FXR", List.of("NR1H4"), List.of("PROTEIN"), List.of("RECEPTOR"), List.of("RECEPTOR"));
        Set<String> expectedNames = Set.of("CYP7A1", "FXR");

        when(kbConfigRepository.findByPipelineId("pipe-1")).thenReturn(Optional.of(config));
        when(alignedResultRepository.findByPipelineId("pipe-1"))
                .thenReturn(Optional.of(new AlignedResultSummary("pipe-1", List.of("CYP7A1", "CYP7A1"), List.of(), List.of())));
        when(kbEventRepository.findByPipelineIdAndTerm("pipe-1", "CYP7A1"))
                .thenReturn(List.of(new KbEvent("e1", "pipe-1", "CYP7A1", "regulates", "FXR", List.of("123"))));
        when(kbObjectRepository.findByPipelineIdAndNames("pipe-1", expectedNames)).thenReturn(List.of(aligned, coOccurring));

        List<KbObject> result = useCase.execute("pipe-1");

        assertEquals(2, result.size());
        assertEquals(List.of("CYP7A1", "FXR"), result.stream().map(KbObject::name).toList());
        verify(kbEventRepository).findByPipelineIdAndTerm("pipe-1", "CYP7A1");
        verify(kbObjectRepository, never()).findAllByPipelineId("pipe-1");
    }

    @Test
    void execute_unrestricted_queriesObjectsPresentInEventsInMongo() {
        KbConfig config = new KbConfig("1", "pipe-1", RestrictionLevel.UNRESTRICTED, "u1", Instant.now(), Instant.now());
        KbObject inEventA = new KbObject("CYP7A1", List.of(), List.of("GENE"), List.of(), List.of());
        KbObject inEventB = new KbObject("FXR", List.of(), List.of("PROTEIN"), List.of(), List.of());
        Set<String> expectedNames = Set.of("CYP7A1", "FXR");

        when(kbConfigRepository.findByPipelineId("pipe-1")).thenReturn(Optional.of(config));
        when(kbEventRepository.findByPipelineId("pipe-1"))
                .thenReturn(List.of(new KbEvent("e1", "pipe-1", "CYP7A1", "regulates", "FXR", List.of("123"))));
        when(kbObjectRepository.findByPipelineIdAndNames("pipe-1", expectedNames)).thenReturn(List.of(inEventA, inEventB));

        List<KbObject> result = useCase.execute("pipe-1");

        assertEquals(2, result.size());
        assertEquals(List.of("CYP7A1", "FXR"), result.stream().map(KbObject::name).toList());
        verify(kbObjectRepository, never()).findAllByPipelineId("pipe-1");
    }

    @Test
    void execute_returnsEmptyWithoutQueryingObjectsWhenAllowedSymbolsEmpty() {
        KbConfig config = new KbConfig("1", "pipe-1", RestrictionLevel.VERY_RESTRICTED, "u1", Instant.now(), Instant.now());
        when(kbConfigRepository.findByPipelineId("pipe-1")).thenReturn(Optional.of(config));
        when(alignedResultRepository.findByPipelineId("pipe-1")).thenReturn(Optional.empty());

        List<KbObject> result = useCase.execute("pipe-1");

        assertTrue(result.isEmpty());
        verify(kbObjectRepository, never()).findAllByPipelineId("pipe-1");
        verify(kbObjectRepository, never()).findByPipelineIdAndNames("pipe-1", Collections.emptySet());
    }

    @Test
    void execute_throwsNoSuchElementWhenConfigMissing() {
        when(kbConfigRepository.findByPipelineId("pipe-1")).thenReturn(Optional.empty());

        assertThrows(NoSuchElementException.class, () -> useCase.execute("pipe-1"));
    }

    @Test
    void execute_throwsNoSuchElementWhenRestrictionNullAndObjectsEmpty() {
        KbConfig config = new KbConfig("1", "pipe-1", null, "u1", Instant.now(), Instant.now());
        when(kbConfigRepository.findByPipelineId("pipe-1")).thenReturn(Optional.of(config));
        when(kbObjectRepository.findAllByPipelineId("pipe-1")).thenReturn(Collections.emptyList());

        assertThrows(NoSuchElementException.class, () -> useCase.execute("pipe-1"));
    }
}
