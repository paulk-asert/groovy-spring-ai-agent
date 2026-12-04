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
package agentdsl

import groovy.transform.CompileStatic
import org.a2aproject.sdk.A2A
import org.a2aproject.sdk.spec.Artifact
import org.a2aproject.sdk.spec.TextPart
import org.springframework.ai.agent.Agent
import org.springframework.ai.agent.ExecutionContext
import org.springframework.ai.agent.a2a.client.A2ARemoteAgent

import java.util.function.BiFunction

/**
 * Remote agents reached over the A2A protocol.
 * Needs {@code spring-ai-agent-a2a-client} on the classpath.
 */
@CompileStatic
class A2aDsl {

    /**
     * A text-in, text-out agent for the A2A agent at the given base URL.
     * The answer is the text of the returned artifacts or, for agents that reply
     * with a plain message and no artifacts, the text of that message.
     */
    static Agent<String, String> remoteAgent(String url) {
        def card = A2A.getAgentCard(url)
        BiFunction<List<Artifact>, ExecutionContext, String> answer = { List<Artifact> artifacts, ExecutionContext ctx ->
            def texts = artifacts.collectMany { it.parts() }.findAll { it instanceof TextPart }.collect { ((TextPart) it).text() }
            texts ? texts.join('\n') : ctx.conversation.messages.last().text
        }
        A2ARemoteAgent.builder(card).inputType(String).outputConverter(String, answer).build()
    }
}
