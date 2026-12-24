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
package com.biopatternsg.infrastructure.adapters.out;

import com.biopatternsg.domain.model.BiologicalObject;
import com.biopatternsg.domain.model.PubtatorResult;
import com.biopatternsg.domain.ports.out.external_repositories.BiologicalObjectsRepository;
import com.biopatternsg.infrastructure.internal_services.QueryBiologicalObjects;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;

import java.util.List;

@ApplicationScoped
@RequiredArgsConstructor
public class BiologicalObjectsRepositoryAdapter implements BiologicalObjectsRepository {

    private final QueryBiologicalObjects queryBiologicalObjects;

    @Override
    public List<BiologicalObject> biologicalObjectsByPipelineAndLevel(String pipelineId, int level) {
        return queryBiologicalObjects.biologicalObjectsByPipelineAndLevel(pipelineId, level);
    }

    @Override
    public List<BiologicalObject> biologicalObjectFatherBrothersAndSons(String pipelineId, String biologicalObjectId) {
        return queryBiologicalObjects.biologicalObjectFatherBrothersAndSons(pipelineId, biologicalObjectId);
    }

    @Override
    public List<BiologicalObject> expertObjectsByPipelineAndLevel(String pipelineId, int level) {
        return queryBiologicalObjects.expertObjectsByPipelineAndLevel(pipelineId, level);
    }

    @Override
    public void upsertPubtatorObjects(List<PubtatorResult.KbObjectItem> objects) {
        queryBiologicalObjects.upsertPubtatorObjects(objects);
    }
}
