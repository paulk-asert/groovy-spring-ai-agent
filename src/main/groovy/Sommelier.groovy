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

import static agentdsl.A2aDsl.remoteAgent
import static agentdsl.AgentDsl.graphAgent

// Two agents on different stacks in one graph: a Spring AI Agent backed by a local
// model picks a whisky, then a Camel route reached over A2A reports the stock.
// Start the Camel agent first: ./gradlew :camel-agent:run

def advisor = WhiskyAgents.advisor(WhiskyAgents.chatModel())
def stock = remoteAgent('http://localhost:8085')

def sommelier = graphAgent(String, String) {
    def recommend = subAgent('recommend', advisor)
    def check = subAgent('check-stock', stock)

    start >> recommend
    recommend.via { it.distillery() } >> check >> end
}

println sommelier.result('I like fruity whisky with no smoke at all. What should I try?').output()
