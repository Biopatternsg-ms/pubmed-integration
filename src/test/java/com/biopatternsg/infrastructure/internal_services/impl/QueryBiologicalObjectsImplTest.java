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
package com.biopatternsg.infrastructure.internal_services.impl;

import com.biopatternsg.domain.model.PubtatorResult;
import com.biopatternsg.infrastructure.adapters.dtos.PubtatorBiologicalObjectRequest;
import com.biopatternsg.infrastructure.clients.internal.BiologicalObjectsHttpClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
@DisplayName("QueryBiologicalObjectsImpl - Mapping and HTTP dispatch to search-biological-objects")
class QueryBiologicalObjectsImplTest {

    @Mock
    private BiologicalObjectsHttpClient biologicalObjectsHttpClient;

    private QueryBiologicalObjectsImpl queryBiologicalObjects;

    @BeforeEach
    void setUp() {
        queryBiologicalObjects = new QueryBiologicalObjectsImpl(biologicalObjectsHttpClient);
    }

    @Test
    @DisplayName("Should skip HTTP call when input list is null, empty, or maps to empty")
    void upsertPubtatorObjects_whenMappedListIsEmpty_shouldSkipHttpCall() {
        queryBiologicalObjects.upsertPubtatorObjects(null);
        queryBiologicalObjects.upsertPubtatorObjects(Collections.emptyList());
        queryBiologicalObjects.upsertPubtatorObjects(Arrays.asList(
                null,
                new PubtatorResult.KbObjectItem("   ", List.of("SYN"), List.of("GENE"))
        ));

        verifyNoInteractions(biologicalObjectsHttpClient);
    }

    @Test
    @DisplayName("Should map valid items and invoke BiologicalObjectsHttpClient.upsertPubtatorObjects")
    void upsertPubtatorObjects_whenMappedListIsNonEmpty_shouldInvokeHttpClient() {
        List<PubtatorResult.KbObjectItem> items = List.of(
                new PubtatorResult.KbObjectItem("IFNG", List.of("IFNG", "IFN-GAMMA"), List.of("protein")),
                new PubtatorResult.KbObjectItem("@CHEMICAL_ATP", List.of("ignored"), List.of("metabolite"))
        );

        queryBiologicalObjects.upsertPubtatorObjects(items);

        List<PubtatorBiologicalObjectRequest> expected = List.of(
                new PubtatorBiologicalObjectRequest("IFNG", List.of("PROTEIN"), List.of("IFNG", "IFN-GAMMA")),
                new PubtatorBiologicalObjectRequest("ATP", List.of("CHEMICAL", "METABOLITE"), List.of("ATP"))
        );
        verify(biologicalObjectsHttpClient, times(1)).upsertPubtatorObjects(expected);
    }
}
