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
package com.biopatternsg.application.usecase;

import com.biopatternsg.domain.model.KbConfig;
import com.biopatternsg.domain.model.RestrictionLevel;
import com.biopatternsg.domain.ports.out.repositories.KbConfigRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

class GetKbConfigUseCaseTest {

    @Mock
    private KbConfigRepository kbConfigRepository;

    private GetKbConfigUseCase useCase;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        useCase = new GetKbConfigUseCase(kbConfigRepository);
    }

    @Test
    void execute_returnsConfigWhenFound() {
        Instant now = Instant.now();
        KbConfig expected = new KbConfig("cfg-1", "pipe-1", RestrictionLevel.RESTRICTED, "user-1", now, now);
        when(kbConfigRepository.findByPipelineId("pipe-1")).thenReturn(Optional.of(expected));

        KbConfig actual = useCase.execute("pipe-1");

        assertEquals(expected, actual);
    }

    @Test
    void execute_throwsNoSuchElementWhenNotFound() {
        when(kbConfigRepository.findByPipelineId("pipe-missing")).thenReturn(Optional.empty());

        assertThrows(NoSuchElementException.class, () -> useCase.execute("pipe-missing"));
    }

    @Test
    void execute_throwsIllegalArgumentWhenBlank() {
        assertThrows(IllegalArgumentException.class, () -> useCase.execute("  "));
    }
}
