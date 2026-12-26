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
package com.biopatternsg.infrastructure.adapters.out.messaging;

import com.biopatternsg.domain.model.PubtatorResult;
import com.biopatternsg.infrastructure.adapters.dtos.PubtatorObjectMessage;
import org.eclipse.microprofile.reactive.messaging.Emitter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("RabbitMqPubtatorObjectsPublisherAdapter - Direct RabbitMQ publishing of normalized PubTator objects")
class RabbitMqPubtatorObjectsPublisherAdapterTest {

    @Mock
    private Emitter<PubtatorObjectMessage> emitter;

    private RabbitMqPubtatorObjectsPublisherAdapter adapter;

    @BeforeEach
    void setUp() {
        adapter = new RabbitMqPubtatorObjectsPublisherAdapter(emitter);
    }

    @Test
    @DisplayName("Should map valid KbObjectItem to PubtatorObjectMessage and publish synchronously")
    void publish_withValidItem_shouldMapAndSendSynchronously() {
        PubtatorResult.KbObjectItem item = new PubtatorResult.KbObjectItem(
                "@gene_CYP7A1",
                List.of("ignored"),
                List.of("protein")
        );
        PubtatorObjectMessage expected = new PubtatorObjectMessage(
                "CYP7A1",
                List.of("GENE", "PROTEIN"),
                List.of("CYP7A1")
        );
        when(emitter.send(expected)).thenReturn(CompletableFuture.completedFuture(null));

        adapter.publish(item);

        verify(emitter, times(1)).send(expected);
    }

    @Test
    @DisplayName("Should return early without publishing when item is null or name is blank")
    void publish_withNullOrBlankItem_shouldNotInvokeEmitter() {
        adapter.publish(null);
        adapter.publish(new PubtatorResult.KbObjectItem(null, List.of("SYN"), List.of("GENE")));
        adapter.publish(new PubtatorResult.KbObjectItem("   ", List.of("SYN"), List.of("GENE")));

        verifyNoInteractions(emitter);
    }

    @Test
    @DisplayName("Should rethrow exception when RabbitMQ emitter fails asynchronously")
    void publish_whenEmitterFails_shouldRethrow() {
        PubtatorResult.KbObjectItem item = new PubtatorResult.KbObjectItem(
                "IFNG",
                List.of("IFNG", "IFN-GAMMA"),
                List.of("PROTEIN")
        );
        CompletableFuture<Void> failedFuture = CompletableFuture.failedFuture(
                new RuntimeException("RabbitMQ broker unreachable\nforged")
        );
        when(emitter.send(any(PubtatorObjectMessage.class))).thenReturn(failedFuture);

        assertThrows(CompletionException.class, () -> adapter.publish(item));
    }
}
