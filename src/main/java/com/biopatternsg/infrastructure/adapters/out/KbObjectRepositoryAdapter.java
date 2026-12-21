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

import com.biopatternsg.domain.model.KbObject;
import com.biopatternsg.domain.model.KbObjectUpsertCommand;
import com.biopatternsg.domain.model.PaginatedResult;
import com.biopatternsg.domain.model.PubtatorResult;
import com.biopatternsg.domain.ports.out.repositories.KbObjectRepository;
import com.biopatternsg.domain.util.BiologicalTermNormalizer;
import com.biopatternsg.domain.util.LogSanitizer;
import com.biopatternsg.infrastructure.mapper.KbObjectMapper;
import com.biopatternsg.infrastructure.mongo.KbObjectCollection;
import com.cifertech.exceptionhandler.exceptions._5xx.InternalServerError;
import com.mongodb.client.model.BulkWriteOptions;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.UpdateOneModel;
import com.mongodb.client.model.UpdateOptions;
import com.mongodb.client.model.Updates;
import com.mongodb.client.model.WriteModel;
import io.quarkus.mongodb.panache.PanacheMongoRepository;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.extern.slf4j.Slf4j;
import org.bson.conversions.Bson;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@ApplicationScoped
public class KbObjectRepositoryAdapter implements KbObjectRepository, PanacheMongoRepository<KbObjectCollection> {

    @Override
    public void saveKbObjects(String pipelineId, Map<String, List<String>> synonyms, Map<String, String> biotypes) {
        if (synonyms == null || synonyms.isEmpty()) {
            return;
        }

        for (Map.Entry<String, List<String>> entry : synonyms.entrySet()) {
            upsertKbObject(pipelineId, new KbObjectUpsertCommand(entry.getKey(), entry.getValue(), biotypes, null));
        }
    }

    @Override
    public void saveKbObjectItems(String pipelineId, List<PubtatorResult.KbObjectItem> objects) {
        if (objects == null || objects.isEmpty()) {
            return;
        }

        for (PubtatorResult.KbObjectItem obj : objects) {
            if (obj != null) {
                upsertKbObject(pipelineId, new KbObjectUpsertCommand(obj.name(), obj.synonyms(), null, obj.biotypes()));
            }
        }
    }

    private void upsertKbObject(String pipelineId, KbObjectUpsertCommand command) {
        String rawName = command.rawName();
        List<String> synonymList = command.synonyms();
        Map<String, String> biotypes = command.biotypes();
        List<String> itemBiotypes = command.itemBiotypes();

        if (rawName == null || rawName.isBlank() || synonymList.isEmpty()) {
            return;
        }

        BiologicalTermNormalizer.NormalizedTerm normalized = BiologicalTermNormalizer.normalize(rawName);
        String name = normalized.term();
        String extractedBiotype = normalized.biotypePrefix();
        List<String> processedSynonyms;

        if (extractedBiotype != null) {
            // En los casos @PREFIJO_SUFIJO, en los sinonimos se guarda el sufijo solamente
            processedSynonyms = List.of(name);
        } else {
            // Para los que no tienen @ el guardado se hace como antes
            processedSynonyms = new ArrayList<>();
            for (String syn : synonymList) {
                if (syn != null && !syn.isBlank()) {
                    processedSynonyms.add(syn.trim());
                }
            }
            if (processedSynonyms.isEmpty()) {
                processedSynonyms.add(name);
            }
        }

        try {
            Set<String> uniqueBiotypes = new LinkedHashSet<>();
            if (extractedBiotype != null && !extractedBiotype.isBlank()) {
                uniqueBiotypes.add(extractedBiotype);
            }

            if (biotypes != null && !biotypes.isEmpty()) {
                String mainBiotype = biotypes.get(rawName);
                if (mainBiotype == null) {
                    mainBiotype = biotypes.get(name);
                }
                if (mainBiotype != null && !mainBiotype.isBlank()) {
                    uniqueBiotypes.add(mainBiotype.trim().toUpperCase());
                }
                for (String syn : synonymList) {
                    if (syn == null || syn.isBlank()) {
                        continue;
                    }
                    String synBiotype = biotypes.get(syn);
                    if (synBiotype == null) {
                        synBiotype = biotypes.getOrDefault(syn.trim(), mainBiotype);
                    }
                    if (synBiotype != null && !synBiotype.isBlank()) {
                        uniqueBiotypes.add(synBiotype.trim().toUpperCase());
                    }
                }
            }

            if (itemBiotypes != null && !itemBiotypes.isEmpty()) {
                for (String b : itemBiotypes) {
                    if (b != null && !b.isBlank()) {
                        uniqueBiotypes.add(b.trim().toUpperCase());
                    }
                }
            }

            List<Bson> updates = new ArrayList<>();
            updates.add(Updates.addEachToSet("synonyms", processedSynonyms));
            updates.add(Updates.setOnInsert("meshRoles", Collections.emptyList()));
            updates.add(Updates.setOnInsert("confirmedRoles", Collections.emptyList()));

            if (!uniqueBiotypes.isEmpty()) {
                updates.add(Updates.addEachToSet("biotypes", new ArrayList<>(uniqueBiotypes)));
            }

            Bson updateOperation = updates.size() == 1
                    ? updates.get(0)
                    : Updates.combine(updates);

            mongoCollection().updateOne(
                    Filters.and(
                            Filters.eq("pipelineId", pipelineId),
                            Filters.eq("name", name)
                    ),
                    updateOperation,
                    new UpdateOptions().upsert(true)
            );
            log.debug("KB object upserted for pipelineId=[{}], name=[{}]: synonyms={}, biotypes={}",
                    LogSanitizer.sanitize(pipelineId), LogSanitizer.sanitize(name),
                    LogSanitizer.sanitizeCollection(processedSynonyms), LogSanitizer.sanitizeCollection(uniqueBiotypes));
        } catch (Exception e) {
            log.error("Error upserting KB object for [{}, {}]: {}",
                    LogSanitizer.sanitize(pipelineId), LogSanitizer.sanitize(name), LogSanitizer.sanitize(e.getMessage()), e);
            throw new InternalServerError(e);
        }
    }

    @Override
    public Map<String, List<String>> findAllSynonymsByPipelineId(String pipelineId) {
        try {
            return find("pipelineId", pipelineId)
                    .stream()
                    .collect(Collectors.toMap(
                            KbObjectCollection::getName,
                            KbObjectCollection::getSynonyms,
                            (existing, replacement) -> existing
                    ));
        } catch (Exception e) {
            log.error("Error finding all KB object synonyms for pipelineId=[{}]: {}",
                    LogSanitizer.sanitize(pipelineId), LogSanitizer.sanitize(e.getMessage()), e);
            throw new InternalServerError(e);
        }
    }

    @Override
    public PaginatedResult<KbObject> findByPipelineId(String pipelineId, int page, int size) {
        try {
            int safePage = Math.max(page, 0);
            var query = find("pipelineId", pipelineId);
            long totalItems = query.count();
            if (size <= 0) {
                return new PaginatedResult<>(Collections.emptyList(), totalItems, 0, safePage, 0);
            }
            int totalPages = (int) Math.ceil((double) totalItems / size);

            List<KbObject> items = query.page(safePage, size)
                    .stream()
                    .map(KbObjectMapper::collectionToModel)
                    .toList();

            return new PaginatedResult<>(items, totalItems, totalPages, safePage, size);
        } catch (Exception e) {
            log.error("Error finding paginated KB objects for pipelineId=[{}]: {}",
                    LogSanitizer.sanitize(pipelineId), LogSanitizer.sanitize(e.getMessage()), e);
            throw new InternalServerError(e);
        }
    }

    @Override
    public List<KbObject> findAllByPipelineId(String pipelineId) {
        try {
            return find("pipelineId", pipelineId)
                    .stream()
                    .map(KbObjectMapper::collectionToModel)
                    .toList();
        } catch (Exception e) {
            log.error("Error finding all KB objects for pipelineId=[{}]: {}",
                    LogSanitizer.sanitize(pipelineId), LogSanitizer.sanitize(e.getMessage()), e);
            throw new InternalServerError(e);
        }
    }

    @Override
    public List<KbObject> findByPipelineIdAndNames(String pipelineId, Set<String> names) {
        if (pipelineId == null || pipelineId.isBlank() || names == null || names.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> cleanNames = names.stream()
                .filter(n -> n != null && !n.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
        if (cleanNames.isEmpty()) {
            return Collections.emptyList();
        }
        try {
            return find("{'pipelineId': ?1, 'name': {'$in': ?2}}", pipelineId, cleanNames)
                    .stream()
                    .map(KbObjectMapper::collectionToModel)
                    .toList();
        } catch (Exception e) {
            log.error("Error finding KB objects by names for pipelineId=[{}]: {}",
                    LogSanitizer.sanitize(pipelineId), LogSanitizer.sanitize(e.getMessage()), e);
            throw new InternalServerError(e);
        }
    }

    @Override
    public Optional<KbObject> findByPipelineIdAndName(String pipelineId, String name) {
        try {
            if (name == null || name.isBlank()) {
                return Optional.empty();
            }
            String cleanName = name.trim();
            var exactResult = find("pipelineId = ?1 and name = ?2", pipelineId, cleanName).firstResultOptional();
            if (exactResult.isPresent()) {
                return exactResult.map(KbObjectMapper::collectionToModel);
            }

            String regex = "^" + java.util.regex.Pattern.quote(cleanName) + "$";
            return find("{'pipelineId': ?1, '$or': [{'name': {'$regex': ?2, '$options': 'i'}}, {'synonyms': {'$regex': ?2, '$options': 'i'}}]}", pipelineId, regex)
                    .firstResultOptional()
                    .map(KbObjectMapper::collectionToModel);
        } catch (Exception e) {
            log.error("Error finding KB object for pipelineId=[{}] and name=[{}]: {}",
                    LogSanitizer.sanitize(pipelineId), LogSanitizer.sanitize(name), LogSanitizer.sanitize(e.getMessage()), e);
            throw new InternalServerError(e);
        }
    }

    @Override
    public void saveDiscoveredRoles(String pipelineId, Map<String, List<String>> meshRolesMap) {
        if (pipelineId == null || pipelineId.isBlank() || meshRolesMap == null || meshRolesMap.isEmpty()) {
            return;
        }
        try {
            Map<String, List<String>> biotypesByName = find("pipelineId", pipelineId).stream()
                    .filter(col -> col.getName() != null)
                    .collect(Collectors.toMap(
                            col -> col.getName().toUpperCase(),
                            col -> col.getBiotypes() != null ? col.getBiotypes() : Collections.emptyList(),
                            (a, b) -> a
                    ));

            List<WriteModel<KbObjectCollection>> writes = new ArrayList<>(meshRolesMap.size());
            for (Map.Entry<String, List<String>> entry : meshRolesMap.entrySet()) {
                String name = entry.getKey();
                if (name == null || name.isBlank()) {
                    continue;
                }
                List<String> meshRoles = entry.getValue() != null ? entry.getValue() : Collections.emptyList();
                List<String> biotypes = biotypesByName.getOrDefault(name.trim().toUpperCase(), Collections.emptyList());
                List<String> confirmedRoles = buildDefaultConfirmedRoles(meshRoles, biotypes);

                writes.add(new UpdateOneModel<>(
                        Filters.and(
                                Filters.eq("pipelineId", pipelineId),
                                Filters.eq("name", name)
                        ),
                        Updates.combine(
                                Updates.set("meshRoles", meshRoles),
                                Updates.set("confirmedRoles", confirmedRoles)
                        ),
                        new UpdateOptions().upsert(true)
                ));
            }
            if (!writes.isEmpty()) {
                mongoCollection().bulkWrite(writes, new BulkWriteOptions().ordered(false));
            }
            log.info("Bulk saved discovered meshRoles and initial confirmedRoles for {} objects in pipelineId=[{}]",
                    writes.size(), LogSanitizer.sanitize(pipelineId));
        } catch (Exception e) {
            log.error("Error saving discovered roles for pipelineId=[{}]: {}",
                    LogSanitizer.sanitize(pipelineId), LogSanitizer.sanitize(e.getMessage()), e);
            throw new InternalServerError(e);
        }
    }

    @Override
    public void updateConfirmedRoles(String pipelineId, Map<String, List<String>> roles) {
        if (roles == null || roles.isEmpty()) {
            return;
        }
        try {
            List<WriteModel<KbObjectCollection>> writes = new ArrayList<>(roles.size());
            for (Map.Entry<String, List<String>> entry : roles.entrySet()) {
                String name = entry.getKey();
                List<String> roleList = entry.getValue() != null ? entry.getValue() : Collections.emptyList();
                writes.add(new UpdateOneModel<>(
                        Filters.and(
                                Filters.eq("pipelineId", pipelineId),
                                Filters.eq("name", name)
                        ),
                        Updates.set("confirmedRoles", roleList),
                        new UpdateOptions().upsert(true)
                ));
            }
            mongoCollection().bulkWrite(writes, new BulkWriteOptions().ordered(false));
            log.info("Bulk updated confirmedRoles for {} objects in pipelineId=[{}]",
                    roles.size(), LogSanitizer.sanitize(pipelineId));
        } catch (Exception e) {
            log.error("Error updating confirmedRoles for pipelineId=[{}]: {}",
                    LogSanitizer.sanitize(pipelineId), LogSanitizer.sanitize(e.getMessage()), e);
            throw new InternalServerError(e);
        }
    }

    @Override
    public void resetConfirmedRoles(String pipelineId) {
        if (pipelineId == null || pipelineId.isBlank()) {
            return;
        }
        try {
            List<KbObjectCollection> objects = find("pipelineId", pipelineId).list();
            if (objects.isEmpty()) {
                return;
            }
            List<WriteModel<KbObjectCollection>> writes = new ArrayList<>(objects.size());
            for (KbObjectCollection obj : objects) {
                List<String> restored = buildDefaultConfirmedRoles(obj.getMeshRoles(), obj.getBiotypes());
                writes.add(new UpdateOneModel<>(
                        Filters.and(
                                Filters.eq("pipelineId", pipelineId),
                                Filters.eq("name", obj.getName())
                        ),
                        Updates.set("confirmedRoles", restored)
                ));
            }
            mongoCollection().bulkWrite(writes, new BulkWriteOptions().ordered(false));
            log.info("Reset confirmedRoles for {} objects in pipelineId=[{}]",
                    writes.size(), LogSanitizer.sanitize(pipelineId));
        } catch (Exception e) {
            log.error("Error resetting confirmedRoles for pipelineId=[{}]: {}",
                    LogSanitizer.sanitize(pipelineId), LogSanitizer.sanitize(e.getMessage()), e);
            throw new InternalServerError(e);
        }
    }

    private static List<String> buildDefaultConfirmedRoles(List<String> meshRoles, List<String> biotypes) {
        Set<String> combined = new LinkedHashSet<>();
        if (meshRoles != null) {
            meshRoles.stream()
                    .filter(r -> r != null && !r.isBlank())
                    .map(String::trim)
                    .forEach(combined::add);
        }
        if (biotypes != null) {
            biotypes.stream()
                    .filter(b -> b != null && !b.isBlank())
                    .map(b -> b.trim().toUpperCase())
                    .forEach(combined::add);
        }
        return new ArrayList<>(combined);
    }
}
