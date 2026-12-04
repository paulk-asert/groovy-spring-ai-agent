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

import groovy.concurrent.Awaitable

// One advisor per available model, all asked the same question at the same time.
// ./gradlew :run -Pmain=Parallel     (set LLMAO_API_KEY to have two models to compare)

def question = 'I like fruity whisky with no smoke at all. What should I try?'
def advisors = WhiskyAgents.chatModels().collectEntries { name, model -> [name, WhiskyAgents.advisor(model)] }

def (answers, nanos) = System.timed {
    def tasks = advisors.collect { name, advisor ->
        async { [name, advisor.result(question).output()] }
    }
    await Awaitable.all(*tasks)
}

answers.each { name, recommendation -> println "$name: $recommendation" }
println "${advisors.size()} model(s) asked in parallel: ${nanos.intdiv(1_000_000)} ms"
