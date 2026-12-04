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

import org.springframework.ai.agent.Agent
import org.springframework.ai.agent.AgentListener
import org.springframework.ai.agent.model.ModelEvent
import org.springframework.ai.agent.model.ModelEvent.ModelCallCompletedEvent
import org.springframework.ai.chat.model.ChatModel
import org.springframework.ai.ollama.OllamaChatModel
import org.springframework.ai.ollama.api.OllamaApi
import org.springframework.ai.ollama.api.OllamaChatOptions
import org.springframework.ai.openai.OpenAiChatModel
import org.springframework.ai.openai.OpenAiChatOptions
import org.springframework.ai.tool.annotation.Tool

import java.time.Duration

import static agentdsl.AgentDsl.modelGraphAgent

// Shared pieces for the examples that use a real model.

record Recommendation(String distillery, String region, String reason) {}

class Cellar {
    static final PROFILES = [
        Laphroaig   : [region: 'Islay', smoky: 4, sweetness: 2, fruity: 1],
        Ardbeg      : [region: 'Islay', smoky: 4, sweetness: 1, fruity: 1],
        Macallan    : [region: 'Speyside', smoky: 1, sweetness: 3, fruity: 3],
        Glenfiddich : [region: 'Speyside', smoky: 0, sweetness: 3, fruity: 3],
        Auchentoshan: [region: 'Lowlands', smoky: 0, sweetness: 2, fruity: 2],
        HighlandPark: [region: 'Islands', smoky: 2, sweetness: 2, fruity: 2],
    ]

    @Tool(description = 'Lists the distilleries in the cellar')
    List<String> distilleries() {
        println '  [tool] distilleries()'
        PROFILES.keySet().toList()
    }

    @Tool(description = 'Returns the region and the smoky, sweetness and fruity scores (0 to 4) of a distillery')
    Map profile(String distillery) {
        println "  [tool] profile($distillery)"
        PROFILES[distillery] ?: [error: "no such distillery: $distillery"]
    }
}

class WhiskyAgents {
    /** A local Ollama model; override with -Dmodel=... */
    static ChatModel ollama() {
        var model = System.getProperty('model', 'qwen3:8b')
        println "Using $model via Ollama"
        OllamaChatModel.builder()
            .ollamaApi(OllamaApi.builder().build())
            .options(OllamaChatOptions.builder().model(model).temperature(0d).build())
            .build()
    }

    /**
     * llmao, the ASF LLM gateway, which speaks the OpenAI protocol.
     * Needs LLMAO_API_KEY; LLMAO_MODEL overrides the model.
     */
    static ChatModel llmao() {
        var env = System.getenv()
        var model = env.LLMAO_MODEL ?: 'qwen3.8-27b'
        println "Using $model via llmao"
        // Qwen3 reasons by default, which can use up the output budget and return an empty answer
        openAiCompatible('https://llm.apache.org/v1', env.LLMAO_API_KEY, model,
            [chat_template_kwargs: [enable_thinking: false]])
    }

    static ChatModel openAiCompatible(String baseUrl, String apiKey, String model, Map<String, Object> extraBody = [:]) {
        OpenAiChatModel.builder()
            .options(OpenAiChatOptions.builder()
                .baseUrl(baseUrl).apiKey(apiKey).model(model).temperature(0d).extraBody(extraBody)
                .timeout(Duration.ofMinutes(5)).build())
            .build()
    }

    /** llmao when LLMAO_API_KEY is set, otherwise local Ollama. */
    static ChatModel chatModel() {
        System.getenv('LLMAO_API_KEY') ? llmao() : ollama()
    }

    /** Reports the model that answered, once per model: a gateway can route to a different one than requested. */
    static AgentListener<ModelEvent> servedModel() {
        Set<String> seen = []
        AgentListener.of(ModelEvent) { event ->
            if (event instanceof ModelCallCompletedEvent) {
                var model = event.response().metadata.model
                if (seen.add(model)) println "Served by $model"
            }
        }
    }

    /** Every model available: local Ollama, plus llmao when LLMAO_API_KEY is set. */
    static Map<String, ChatModel> chatModels() {
        [Ollama: ollama()] + (System.getenv('LLMAO_API_KEY') ? [llmao: llmao()] : [:])
    }

    static Agent<String, Recommendation> advisor(ChatModel chatModel) {
        modelGraphAgent(chatModel, String, Recommendation) {
            name 'whisky-advisor'
            instructions '''You recommend one whisky from the cellar. Always look up the cellar
                with the tools before answering; never rely on your own knowledge of whisky.'''
            tools new Cellar()
            listener servedModel()

            start >> toolCallLoop(Recommendation) >> end
        }
    }
}
