/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import org.springframework.ai.agent.model.ModelEvent.ModelFrameEvent
import org.springframework.ai.agent.tools.ToolEvent.ToolCallStartedEvent
import org.springframework.ai.chat.model.frame.ChatModelFrame.ReasoningDelta
import org.springframework.ai.chat.model.frame.ChatModelFrame.TextDelta

import static agentdsl.AgentDsl.modelGraphAgent

// Following a run while it happens: events arrive on a Source, read with a blocking loop.
// ./gradlew :run -Pmain=Streaming

def agent = modelGraphAgent(WhiskyAgents.chatModel()) {
    instructions '''You write a two-sentence tasting note for a whisky from the cellar.
        Look up its profile with the tools first.'''
    tools new Cellar()

    start >> toolCallLoop() >> end
}

try (def run = agent.run('Write a tasting note for Highland Park.')) {
    def events = run.events()
    def thinking = 0
    while (events.receiveNext()) {
        def event = events.next()
        switch (event) {
            case ToolCallStartedEvent -> println "[calling ${event.name()} ${event.arguments()}]"
            case ModelFrameEvent -> {
                def frame = event.frame()
                if (frame instanceof ReasoningDelta) thinking++
                else if (frame instanceof TextDelta) {
                    if (thinking) println "[$thinking reasoning frames]"
                    thinking = 0
                    print frame.text()
                    System.out.flush()
                }
            }
            default -> {}
        }
    }
    println()
}
