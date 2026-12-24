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
package com.biopatternsg.application.services.impl;

import com.biopatternsg.domain.model.BiologicalObject;
import com.biopatternsg.domain.model.PubtatorResult;
import com.biopatternsg.domain.ports.out.external_repositories.BiologicalObjectsRepository;
import com.biopatternsg.domain.ports.out.messaging.PubtatorObjectQueuePublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("BiologicalObjectsServiceImpl - PubTator objects queue publishing and catalog reads")
class BiologicalObjectsServiceImplTest {

    @Mock
    private BiologicalObjectsRepository biologicalObjectsRepository;

    @Mock
    private PubtatorObjectQueuePublisher pubtatorObjectQueuePublisher;

    private BiologicalObjectsServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new BiologicalObjectsServiceImpl(biologicalObjectsRepository, pubtatorObjectQueuePublisher);
    }

    @Test
    @DisplayName("When objects list is null, should return 0 without calling publisher")
    void publishPubtatorObjects_withNullList_shouldReturnZero() {
        int enqueued = service.publishPubtatorObjects(null);

        assertEquals(0, enqueued);
        verifyNoInteractions(pubtatorObjectQueuePublisher);
    }

    @Test
    @DisplayName("When objects list is empty, should return 0 without calling publisher")
    void publishPubtatorObjects_withEmptyList_shouldReturnZero() {
        int enqueued = service.publishPubtatorObjects(Collections.emptyList());

        assertEquals(0, enqueued);
        verifyNoInteractions(pubtatorObjectQueuePublisher);
    }

    @Test
    @DisplayName("Should skip invalid items, isolate per-item publish failures, and return enqueued count")
    void publishPubtatorObjects_withMixedValidSkippedAndFailedItems_shouldIsolateFailures() {
        PubtatorResult.KbObjectItem firstValid = new PubtatorResult.KbObjectItem("IFNG", List.of("IFNG"), List.of("PROTEIN"));
        PubtatorResult.KbObjectItem failingItem = new PubtatorResult.KbObjectItem("CYP7A1", List.of("CYP7A1"), List.of("GENE"));
        PubtatorResult.KbObjectItem secondValid = new PubtatorResult.KbObjectItem("@CHEMICAL_ATP", List.of("ATP"), List.of("CHEMICAL"));

        List<PubtatorResult.KbObjectItem> items = Arrays.asList(
                null,
                new PubtatorResult.KbObjectItem("   ", List.of("SYN"), List.of("GENE")),
                firstValid,
                failingItem,
                secondValid
        );

        doNothing().when(pubtatorObjectQueuePublisher).publish(firstValid);
        doThrow(new RuntimeException("RabbitMQ timeout\nforged"))
                .when(pubtatorObjectQueuePublisher).publish(failingItem);
        doNothing().when(pubtatorObjectQueuePublisher).publish(secondValid);

        int enqueued = service.publishPubtatorObjects(items);

        assertEquals(2, enqueued);
        verify(pubtatorObjectQueuePublisher, times(1)).publish(firstValid);
        verify(pubtatorObjectQueuePublisher, times(1)).publish(failingItem);
        verify(pubtatorObjectQueuePublisher, times(1)).publish(secondValid);
        verifyNoInteractions(biologicalObjectsRepository);
    }

    @Test
    @DisplayName("Should delegate existing catalog read queries to BiologicalObjectsRepository")
    void readMethods_shouldDelegateToRepository() {
        List<BiologicalObject> expected = List.of();
        when(biologicalObjectsRepository.biologicalObjectsByPipelineAndLevel("pipe-1", 1)).thenReturn(expected);
        when(biologicalObjectsRepository.biologicalObjectFatherBrothersAndSons("pipe-1", "obj-1")).thenReturn(expected);

        assertEquals(expected, service.getBiologicalObjectsByLevel("pipe-1", 1));
        assertEquals(expected, service.getBiologicalObjectFatherBrothersAndSons("pipe-1", "obj-1"));
        verify(biologicalObjectsRepository, times(1)).biologicalObjectsByPipelineAndLevel("pipe-1", 1);
        verify(biologicalObjectsRepository, times(1)).biologicalObjectFatherBrothersAndSons("pipe-1", "obj-1");
    }
}
