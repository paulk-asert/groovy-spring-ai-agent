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

import org.springframework.ai.agent.InteractionRequiredException
import org.springframework.ai.agent.checkpoint.CheckpointFeature
import org.springframework.ai.agent.checkpoint.FileCheckpointStore
import org.springframework.ai.agent.test.ScriptedChatModel

import static agentdsl.AgentDsl.modelGraphAgent

// Human in the loop: the run pauses for approval, is checkpointed to disk,
// and is resumed by a different agent instance, as it would be after a restart.
// The human replies with the order to place, which they may have amended.

record Order(String distillery, int bottles) {}

def store = new FileCheckpointStore(new File('build/checkpoints'))

def buildAgent = { chatModel ->
    modelGraphAgent(chatModel) {
        enable new CheckpointFeature(store)

        def draft = toolCallLoop(Order, 'draft')
        def approve = interrupt('approve', Order, Order) { "Place an order for $it.bottles x $it.distillery?" }
        def place = node('place', Order, String) { "Ordered $it.bottles x $it.distillery" }
        def cancel = node('cancel', Order, String) { 'Nothing ordered' }

        start >> draft >> approve
        approve.when { it.bottles() > 0 } >> place >> end
        approve >> cancel >> end
    }
}

def before = buildAgent(new ScriptedChatModel().reply('{"distillery": "Glenfiddich", "bottles": 6}'))
def paused = null
try {
    before.result('Order me half a case of something fruity')
    assert false, 'expected the run to pause'
} catch (InteractionRequiredException e) {
    paused = e
    println "Paused at $e.path: $e.payload"
}

// a fresh agent and model: only the checkpoint store is shared
def after = buildAgent(new ScriptedChatModel())
def result = after.resumeResult(paused.runId, new Order('Glenfiddich', 2))
println result.output()
assert result.output() == 'Ordered 2 x Glenfiddich'
