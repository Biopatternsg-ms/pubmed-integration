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

import com.biopatternsg.domain.model.PubtatorResult;
import com.biopatternsg.domain.ports.out.external_repositories.BiologicalObjectsRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;

import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
@DisplayName("BiologicalObjectsServiceImpl - PubTator objects dispatch delegation")
class BiologicalObjectsServiceImplTest {

    @Mock
    private BiologicalObjectsRepository biologicalObjectsRepository;

    private BiologicalObjectsServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new BiologicalObjectsServiceImpl(biologicalObjectsRepository);
    }

    @Test
    @DisplayName("When objects list is null, should no-op without calling repository")
    void upsertPubtatorObjects_withNullList_shouldSkipRepository() {
        service.upsertPubtatorObjects(null);

        verifyNoInteractions(biologicalObjectsRepository);
    }

    @Test
    @DisplayName("When objects list is empty, should no-op without calling repository")
    void upsertPubtatorObjects_withEmptyList_shouldSkipRepository() {
        service.upsertPubtatorObjects(Collections.emptyList());

        verifyNoInteractions(biologicalObjectsRepository);
    }

    @Test
    @DisplayName("When objects list is non-empty, should delegate to repository")
    void upsertPubtatorObjects_withNonEmptyList_shouldDelegateToRepository() {
        List<PubtatorResult.KbObjectItem> items = List.of(
                new PubtatorResult.KbObjectItem("IFNG", List.of("IFNG", "IFN-GAMMA"), List.of("PROTEIN"))
        );

        service.upsertPubtatorObjects(items);

        verify(biologicalObjectsRepository, times(1)).upsertPubtatorObjects(items);
    }
}
