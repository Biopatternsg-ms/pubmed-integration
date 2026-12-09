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
package com.biopatternsg.infrastructure.mapper;

import com.biopatternsg.domain.model.KbObject;
import com.biopatternsg.infrastructure.adapters.dtos.BiologicalObjectResponse;
import com.biopatternsg.infrastructure.mongo.KbObjectCollection;

import java.util.Collections;
import java.util.List;

/**
 * Stateless pure mapper between {@link KbObjectCollection} and {@link KbObject}.
 */
public final class KbObjectMapper {

    private KbObjectMapper() {
    }

    public static KbObject collectionToModel(KbObjectCollection col) {
        if (col == null) {
            return null;
        }
        return new KbObject(
                col.getName(),
                col.getSynonyms() != null ? col.getSynonyms() : Collections.emptyList(),
                col.getBiotypes() != null ? col.getBiotypes() : Collections.emptyList(),
                col.getMeshRoles() != null ? col.getMeshRoles() : Collections.emptyList(),
                col.getConfirmedRoles() != null ? col.getConfirmedRoles() : Collections.emptyList()
        );
    }

    public static List<KbObject> collectionToModelList(List<KbObjectCollection> cols) {
        if (cols == null) {
            return Collections.emptyList();
        }
        return cols.stream()
                .map(KbObjectMapper::collectionToModel)
                .toList();
    }

    public static BiologicalObjectResponse modelToResponse(KbObject model) {
        if (model == null) {
            return null;
        }
        return new BiologicalObjectResponse(
                model.name(),
                model.synonyms() != null ? model.synonyms() : Collections.emptyList(),
                model.biotypes() != null ? model.biotypes() : Collections.emptyList(),
                model.meshRoles() != null ? model.meshRoles() : Collections.emptyList(),
                model.confirmedRoles() != null ? model.confirmedRoles() : Collections.emptyList()
        );
    }
}
