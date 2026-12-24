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

import com.biopatternsg.domain.model.PubtatorResult;
import com.biopatternsg.domain.util.BiologicalTermNormalizer;
import com.biopatternsg.infrastructure.adapters.dtos.PubtatorBiologicalObjectRequest;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Stateless pure mapper converting domain {@link PubtatorResult.KbObjectItem} entries
 * into normalized {@link PubtatorBiologicalObjectRequest} payloads for {@code search-biological-objects}.
 */
public final class BiologicalObjectsMapper {

    private BiologicalObjectsMapper() {
    }

    public static List<PubtatorBiologicalObjectRequest> kbObjectItemListToPubtatorRequests(
            List<PubtatorResult.KbObjectItem> items
    ) {
        if (items == null || items.isEmpty()) {
            return Collections.emptyList();
        }
        return items.stream()
                .map(BiologicalObjectsMapper::kbObjectItemToPubtatorRequest)
                .filter(Objects::nonNull)
                .toList();
    }

    public static PubtatorBiologicalObjectRequest kbObjectItemToPubtatorRequest(PubtatorResult.KbObjectItem item) {
        if (item == null || item.name() == null || item.name().isBlank()) {
            return null;
        }
        BiologicalTermNormalizer.NormalizedTerm normalized = BiologicalTermNormalizer.normalize(item.name());
        String cleanName = normalized.term();
        if (cleanName == null || cleanName.isBlank()) {
            return null;
        }

        List<String> biotypes = buildNormalizedBiotypes(normalized.biotypePrefix(), item.biotypes());
        List<String> synonyms = buildNormalizedSynonyms(cleanName, normalized.biotypePrefix(), item.synonyms());
        return new PubtatorBiologicalObjectRequest(cleanName, biotypes, synonyms);
    }

    private static List<String> buildNormalizedBiotypes(String biotypePrefix, List<String> rawBiotypes) {
        Set<String> uniqueBiotypes = new LinkedHashSet<>();
        if (biotypePrefix != null && !biotypePrefix.isBlank()) {
            uniqueBiotypes.add(biotypePrefix.trim().toUpperCase());
        }
        if (rawBiotypes != null) {
            rawBiotypes.stream()
                    .filter(b -> b != null && !b.isBlank())
                    .map(b -> b.trim().toUpperCase())
                    .forEach(uniqueBiotypes::add);
        }
        return List.copyOf(uniqueBiotypes);
    }

    private static List<String> buildNormalizedSynonyms(
            String cleanName,
            String biotypePrefix,
            List<String> rawSynonyms
    ) {
        if (biotypePrefix != null) {
            return List.of(cleanName);
        }
        Set<String> uniqueSynonyms = new LinkedHashSet<>();
        if (rawSynonyms != null) {
            rawSynonyms.stream()
                    .filter(s -> s != null && !s.isBlank())
                    .map(String::trim)
                    .forEach(uniqueSynonyms::add);
        }
        if (uniqueSynonyms.isEmpty()) {
            return List.of(cleanName);
        }
        return List.copyOf(uniqueSynonyms);
    }
}
