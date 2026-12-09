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

import com.biopatternsg.domain.model.KbConfig;
import com.biopatternsg.domain.model.RestrictionLevel;
import com.biopatternsg.infrastructure.adapters.dtos.KbConfigResponse;
import com.biopatternsg.infrastructure.mongo.KbConfigCollection;

/**
 * Stateless pure mapper between {@link KbConfigCollection}, {@link KbConfig}, and {@link KbConfigResponse}.
 */
public final class KbConfigMapper {

    private KbConfigMapper() {
    }

    public static KbConfig collectionToModel(KbConfigCollection col) {
        if (col == null) {
            return null;
        }
        return new KbConfig(
                col.id != null ? col.id.toHexString() : null,
                col.getPipelineId(),
                RestrictionLevel.fromString(col.getRestrictionLevel()),
                col.getUpdatedBy(),
                col.getCreatedAt(),
                col.getUpdatedAt()
        );
    }

    public static KbConfigResponse modelToResponse(KbConfig model) {
        if (model == null) {
            return null;
        }
        return new KbConfigResponse(
                model.id(),
                model.pipelineId(),
                model.restrictionLevel() != null ? model.restrictionLevel().name() : null,
                model.updatedAt()
        );
    }
}
