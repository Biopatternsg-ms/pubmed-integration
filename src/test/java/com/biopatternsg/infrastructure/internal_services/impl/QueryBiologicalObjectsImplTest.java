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

import com.biopatternsg.domain.model.BiologicalObject;
import com.biopatternsg.infrastructure.adapters.dtos.FatherBrothersAndSonsRequest;
import com.biopatternsg.infrastructure.adapters.dtos.NameAndSynonymRequest;
import com.biopatternsg.infrastructure.clients.internal.BiologicalObjectsHttpClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("QueryBiologicalObjectsImpl - HTTP read queries to search-biological-objects")
class QueryBiologicalObjectsImplTest {

    @Mock
    private BiologicalObjectsHttpClient biologicalObjectsHttpClient;

    private QueryBiologicalObjectsImpl queryBiologicalObjects;

    @BeforeEach
    void setUp() {
        queryBiologicalObjects = new QueryBiologicalObjectsImpl(biologicalObjectsHttpClient);
    }

    @Test
    @DisplayName("Should delegate biologicalObjectsByPipelineAndLevel to HTTP client")
    void biologicalObjectsByPipelineAndLevel_shouldDelegateToHttpClient() {
        List<BiologicalObject> expected = List.of();
        NameAndSynonymRequest request = new NameAndSynonymRequest("pipeline-1", 1);
        when(biologicalObjectsHttpClient.biologicalObjectsByPipelineAndLevel(request)).thenReturn(expected);

        List<BiologicalObject> result = queryBiologicalObjects.biologicalObjectsByPipelineAndLevel("pipeline-1", 1);

        assertEquals(expected, result);
        verify(biologicalObjectsHttpClient, times(1)).biologicalObjectsByPipelineAndLevel(request);
    }

    @Test
    @DisplayName("Should delegate biologicalObjectFatherBrothersAndSons to HTTP client")
    void biologicalObjectFatherBrothersAndSons_shouldDelegateToHttpClient() {
        List<BiologicalObject> expected = List.of();
        FatherBrothersAndSonsRequest request = new FatherBrothersAndSonsRequest("pipeline-1", "obj-1");
        when(biologicalObjectsHttpClient.biologicalObjectFatherBrothersAndSons(request)).thenReturn(expected);

        List<BiologicalObject> result = queryBiologicalObjects.biologicalObjectFatherBrothersAndSons("pipeline-1", "obj-1");

        assertEquals(expected, result);
        verify(biologicalObjectsHttpClient, times(1)).biologicalObjectFatherBrothersAndSons(request);
    }

    @Test
    @DisplayName("Should delegate expertObjectsByPipelineAndLevel to HTTP client")
    void expertObjectsByPipelineAndLevel_shouldDelegateToHttpClient() {
        List<BiologicalObject> expected = List.of();
        NameAndSynonymRequest request = new NameAndSynonymRequest("pipeline-1", 2);
        when(biologicalObjectsHttpClient.expertObjectsByPipelineAndLevel(request)).thenReturn(expected);

        List<BiologicalObject> result = queryBiologicalObjects.expertObjectsByPipelineAndLevel("pipeline-1", 2);

        assertEquals(expected, result);
        verify(biologicalObjectsHttpClient, times(1)).expertObjectsByPipelineAndLevel(request);
    }
}
