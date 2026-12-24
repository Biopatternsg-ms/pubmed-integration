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
import com.biopatternsg.domain.ports.out.messaging.PubtatorObjectQueuePublisher;
import com.biopatternsg.domain.util.LogSanitizer;
import com.biopatternsg.infrastructure.adapters.dtos.PubtatorObjectMessage;
import com.biopatternsg.infrastructure.mapper.BiologicalObjectsMapper;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.eclipse.microprofile.reactive.messaging.Emitter;
import org.eclipse.microprofile.reactive.messaging.OnOverflow;

@Slf4j
@ApplicationScoped
public class RabbitMqPubtatorObjectsPublisherAdapter implements PubtatorObjectQueuePublisher {

    private final Emitter<PubtatorObjectMessage> emitter;

    public RabbitMqPubtatorObjectsPublisherAdapter(
            @Channel("pubtator-objects-out") @OnOverflow(OnOverflow.Strategy.UNBOUNDED_BUFFER)
            Emitter<PubtatorObjectMessage> emitter
    ) {
        this.emitter = emitter;
    }

    @Override
    public void publish(PubtatorResult.KbObjectItem item) {
        PubtatorObjectMessage message = BiologicalObjectsMapper.kbObjectItemToPubtatorMessage(item);
        if (message == null) {
            return;
        }
        try {
            emitter.send(message).toCompletableFuture().join();
        } catch (Exception e) {
            log.error("Failed to publish PubTator biological object [{}] to RabbitMQ: {}",
                    LogSanitizer.sanitize(message.name()), LogSanitizer.sanitize(e.getMessage()), e);
            throw e;
        }
    }
}
