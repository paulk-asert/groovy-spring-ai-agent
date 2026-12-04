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

import groovy.transform.CompileStatic
import org.springframework.ai.agent.Agent
import org.springframework.ai.agent.test.ScriptedChatModel
import org.springframework.ai.chat.messages.UserMessage
import org.springframework.ai.chat.model.ChatModel

import static agentdsl.AgentDsl.modelGraphAgent

// Conditional and transforming edges: a draft is reviewed and, if it oversells, rewritten.

record Review(boolean clean, String text) {}

@CompileStatic
class Guardrail {
    static Agent<String, String> build(ChatModel chatModel) {
        modelGraphAgent(chatModel) {
            instructions 'You write one-line tasting notes.'

            def draft = toolCallLoop('draft')
            def review = node('review', String, Review) { text ->
                new Review(!text.toLowerCase().contains('best'), text)
            }
            def soften = node('soften', Review, String) { flagged, ctx ->
                ctx.call(new UserMessage('Rewrite that without superlatives.')).text
            }

            start >> draft >> review
            review.when { it.clean() }.via { it.text() } >> end
            review >> soften >> end
        }
    }

    static void main(String[] args) {
        def clean = build(new ScriptedChatModel().reply('Smoky, with a long finish.'))
        assert clean.result('Describe Laphroaig 10').output() == 'Smoky, with a long finish.'

        def model = new ScriptedChatModel()
            .reply('The best whisky ever made.')
            .reply('Peaty and medicinal, with a long finish.')
        def softened = build(model).result('Describe Laphroaig 10')
        assert softened.output() == 'Peaty and medicinal, with a long finish.'
        softened.messages().each { println "${it.messageType}: ${it.text}" }
    }
}
