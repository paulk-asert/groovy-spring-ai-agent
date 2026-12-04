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

// A real model (llmao if LLMAO_API_KEY is set, otherwise local Ollama) calling Groovy tools and returning a typed answer.
// ./gradlew :run -Pmain=WhiskyAdvisor [-Dmodel=qwen3:8b]

def advisor = WhiskyAgents.advisor(WhiskyAgents.chatModel())

def result = advisor.result('I like fruity whisky with no smoke at all. What should I try?')
println result.output()
println "tokens: ${result.usage().totalTokens}"
