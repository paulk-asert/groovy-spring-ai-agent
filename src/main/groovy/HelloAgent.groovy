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

import org.springframework.ai.agent.graph.ModelGraphAgent
import org.springframework.ai.agent.graph.builtins.AgentNodes
import org.springframework.ai.agent.graph.builtins.ToolCallLoop
import org.springframework.ai.agent.test.ScriptedChatModel
import org.springframework.ai.graph.Graph
import org.springframework.ai.tool.annotation.Tool

// The Java API used directly from Groovy, with a scripted model so no LLM is needed.

class DistilleryTools {
    @Tool(description = 'Returns the region of a Scotch whisky distillery')
    String region(String distillery) {
        [Laphroaig: 'Islay', Macallan: 'Speyside'].get(distillery, 'unknown')
    }
}

def chatModel = new ScriptedChatModel()
    .replyWithToolCall('region', '{"distillery": "Laphroaig"}')
    .reply('Laphroaig is an Islay distillery.')

def graph = Graph.builder().inputType(String).outputType(String).build { g ->
    def loop = AgentNodes.subgraph('toolCallLoop', ToolCallLoop.create())
    g.edge(g.start, loop)
    g.edge(loop, g.end)
}

def agent = ModelGraphAgent.builder(graph, chatModel)
    .name('whisky')
    .instructions('You answer questions about Scotch whisky.')
    .tools(new DistilleryTools())
    .build()

def result = agent.result('Where is Laphroaig made?')
println result.output()
result.messages().each { println "  ${it.messageType}: ${it.text ?: it}" }
assert result.output() == 'Laphroaig is an Islay distillery.'
