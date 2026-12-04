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

// groovy --parameters scripts/hello.groovy
@Grab('org.springframework.experimental.ai:spring-ai-agent:0.8.0')
@Grab('org.springframework.experimental.ai:spring-ai-agent-test:0.8.0')
@Grab('org.slf4j:slf4j-nop:2.0.17')
import org.springframework.ai.agent.graph.ModelGraphAgent
import org.springframework.ai.agent.graph.builtins.AgentNodes
import org.springframework.ai.agent.graph.builtins.ToolCallLoop
import org.springframework.ai.agent.test.ScriptedChatModel
import org.springframework.ai.graph.Graph
import org.springframework.ai.tool.annotation.Tool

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

def agent = ModelGraphAgent.builder(graph, chatModel).tools(new DistilleryTools()).build()

def result = agent.result('Where is Laphroaig made?')
println result.messages()*.messageType
println result.output()
