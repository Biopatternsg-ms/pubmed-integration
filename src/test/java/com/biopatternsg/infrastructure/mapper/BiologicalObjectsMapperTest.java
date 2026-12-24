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
import com.biopatternsg.infrastructure.adapters.dtos.PubtatorObjectMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("BiologicalObjectsMapper - Normalization of KbObjectItem to PubtatorObjectMessage")
class BiologicalObjectsMapperTest {

    @Test
    @DisplayName("Should return empty list for null or empty input list")
    void kbObjectItemListToPubtatorMessages_withNullOrEmpty_shouldReturnEmptyList() {
        assertTrue(BiologicalObjectsMapper.kbObjectItemListToPubtatorMessages(null).isEmpty());
        assertTrue(BiologicalObjectsMapper.kbObjectItemListToPubtatorMessages(Collections.emptyList()).isEmpty());
    }

    @Test
    @DisplayName("Should return null for null item or blank name and skip them in list mapping")
    void kbObjectItemToPubtatorMessage_withNullOrBlankName_shouldReturnNull() {
        assertNull(BiologicalObjectsMapper.kbObjectItemToPubtatorMessage(null));
        assertNull(BiologicalObjectsMapper.kbObjectItemToPubtatorMessage(
                new PubtatorResult.KbObjectItem(null, List.of("SYN"), List.of("GENE"))));
        assertNull(BiologicalObjectsMapper.kbObjectItemToPubtatorMessage(
                new PubtatorResult.KbObjectItem("   ", List.of("SYN"), List.of("GENE"))));

        List<PubtatorResult.KbObjectItem> mixed = Arrays.asList(
                null,
                new PubtatorResult.KbObjectItem("  ", List.of("SYN"), List.of("GENE")),
                new PubtatorResult.KbObjectItem("IFNG", List.of("IFNG"), List.of("protein"))
        );

        List<PubtatorObjectMessage> result = BiologicalObjectsMapper.kbObjectItemListToPubtatorMessages(mixed);
        assertEquals(1, result.size());
        assertEquals("IFNG", result.get(0).name());
    }

    @Test
    @DisplayName("Should normalize @PREFIX_SUFFIX name, merge biotypes, and set synonyms to clean name only")
    void kbObjectItemToPubtatorMessage_withPrefixedName_shouldNormalizeCorrectly() {
        PubtatorResult.KbObjectItem item = new PubtatorResult.KbObjectItem(
                "@chemical_ATP",
                List.of("adenosine triphosphate", "ATP"),
                Arrays.asList(" small_molecule ", "CHEMICAL", " ", null, "small_molecule")
        );

        PubtatorObjectMessage message = BiologicalObjectsMapper.kbObjectItemToPubtatorMessage(item);

        assertEquals(new PubtatorObjectMessage(
                "ATP",
                List.of("CHEMICAL", "SMALL_MOLECULE"),
                List.of("ATP")
        ), message);
    }

    @Test
    @DisplayName("Should trim and deduplicate biotypes and synonyms for plain names")
    void kbObjectItemToPubtatorMessage_withPlainName_shouldNormalizeAndDeduplicate() {
        PubtatorResult.KbObjectItem item = new PubtatorResult.KbObjectItem(
                "  IFNG  ",
                Arrays.asList(" IFNG ", " ", null, "IFNG", " IFN-GAMMA "),
                Arrays.asList(" protein ", "PROTEIN", " cytokine ", null, "  ")
        );

        PubtatorObjectMessage message = BiologicalObjectsMapper.kbObjectItemToPubtatorMessage(item);

        assertEquals(new PubtatorObjectMessage(
                "IFNG",
                List.of("PROTEIN", "CYTOKINE"),
                List.of("IFNG", "IFN-GAMMA")
        ), message);
    }

    @Test
    @DisplayName("Should fall back to clean name as sole synonym when plain item has no valid synonyms")
    void kbObjectItemToPubtatorMessage_withPlainNameAndEmptySynonyms_shouldFallbackToName() {
        PubtatorResult.KbObjectItem nullSynonyms = new PubtatorResult.KbObjectItem("TLR2", null, List.of("gene"));
        PubtatorResult.KbObjectItem blankSynonyms = new PubtatorResult.KbObjectItem("TLR4", Arrays.asList(" ", null), null);

        PubtatorObjectMessage msg1 = BiologicalObjectsMapper.kbObjectItemToPubtatorMessage(nullSynonyms);
        PubtatorObjectMessage msg2 = BiologicalObjectsMapper.kbObjectItemToPubtatorMessage(blankSynonyms);

        assertEquals(new PubtatorObjectMessage("TLR2", List.of("GENE"), List.of("TLR2")), msg1);
        assertEquals(new PubtatorObjectMessage("TLR4", List.of(), List.of("TLR4")), msg2);
    }
}
