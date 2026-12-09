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

import com.biopatternsg.domain.model.KbConfig;
import com.biopatternsg.domain.model.KbConfigSaveResult;
import com.biopatternsg.domain.ports.out.repositories.KbConfigRepository;
import com.biopatternsg.domain.util.LogSanitizer;
import com.biopatternsg.infrastructure.mapper.KbConfigMapper;
import com.biopatternsg.infrastructure.mongo.KbConfigCollection;
import com.cifertech.exceptionhandler.exceptions._5xx.InternalServerError;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Indexes;
import io.quarkus.mongodb.panache.PanacheMongoRepository;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.extern.slf4j.Slf4j;

import java.time.Instant;
import java.util.Optional;

@Slf4j
@ApplicationScoped
public class KbConfigRepositoryAdapter implements KbConfigRepository, PanacheMongoRepository<KbConfigCollection> {

    @PostConstruct
    void ensureUniqueIndex() {
        try {
            mongoCollection().createIndex(
                    Indexes.ascending("pipelineId"),
                    new IndexOptions().unique(true)
            );
        } catch (Exception e) {
            log.warn("Could not ensure unique index on kb_configs.pipelineId: {}",
                    LogSanitizer.sanitize(e.getMessage()));
        }
    }

    @Override
    public KbConfigSaveResult upsert(KbConfig config) {
        try {
            Optional<KbConfigCollection> existingOpt = find("pipelineId", config.pipelineId()).firstResultOptional();
            Instant now = Instant.now();

            if (existingOpt.isPresent()) {
                KbConfigCollection existing = existingOpt.get();
                existing.setRestrictionLevel(config.restrictionLevel().name());
                existing.setUpdatedBy(config.updatedBy());
                existing.setUpdatedAt(now);
                update(existing);
                return new KbConfigSaveResult(KbConfigMapper.collectionToModel(existing), false);
            }

            KbConfigCollection created = new KbConfigCollection();
            created.setPipelineId(config.pipelineId());
            created.setRestrictionLevel(config.restrictionLevel().name());
            created.setUpdatedBy(config.updatedBy());
            created.setCreatedAt(now);
            created.setUpdatedAt(now);
            persist(created);
            return new KbConfigSaveResult(KbConfigMapper.collectionToModel(created), true);
        } catch (Exception e) {
            log.error("Error upserting kb_config for pipelineId=[{}]: {}",
                    LogSanitizer.sanitize(config.pipelineId()), LogSanitizer.sanitize(e.getMessage()), e);
            throw new InternalServerError(e);
        }
    }

    @Override
    public Optional<KbConfig> findByPipelineId(String pipelineId) {
        if (pipelineId == null || pipelineId.isBlank()) {
            return Optional.empty();
        }
        try {
            return find("pipelineId", pipelineId.trim())
                    .firstResultOptional()
                    .map(KbConfigMapper::collectionToModel);
        } catch (Exception e) {
            log.error("Error finding kb_config for pipelineId=[{}]: {}",
                    LogSanitizer.sanitize(pipelineId), LogSanitizer.sanitize(e.getMessage()), e);
            throw new InternalServerError(e);
        }
    }
}
