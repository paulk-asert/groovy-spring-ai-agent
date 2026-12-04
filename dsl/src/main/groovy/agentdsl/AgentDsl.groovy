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
import groovy.transform.stc.ClosureParams
import groovy.transform.stc.FromString
import org.springframework.ai.agent.AbstractAgentBuilder
import org.springframework.ai.agent.Agent
import org.springframework.ai.agent.AgentListener
import org.springframework.ai.agent.ExecutionContext
import org.springframework.ai.agent.Feature
import org.springframework.ai.agent.ModelExecutionContext
import org.springframework.ai.agent.SelectionPolicy
import org.springframework.ai.agent.graph.GraphAgent
import org.springframework.ai.agent.graph.ModelGraphAgent
import org.springframework.ai.agent.graph.ModelGraphAgentBuilder
import org.springframework.ai.agent.graph.builtins.AgentNodes
import org.springframework.ai.agent.graph.builtins.ToolCallLoop
import org.springframework.ai.chat.model.ChatModel
import org.springframework.ai.graph.Graph
import org.springframework.ai.graph.Node

import java.util.function.BiFunction
import java.util.function.Function

/**
 * A prototype Groovy DSL over the Spring AI Agent builders.
 * Use with {@code import static agentdsl.AgentDsl.*}.
 */
@CompileStatic
class AgentDsl {

    /** An agent whose graph orchestrates plain nodes and other agents, with no model of its own. */
    static <I, O> GraphAgent<I, O> graphAgent(Class<I> input, Class<O> output,
            @DelegatesTo(type = 'agentdsl.GraphAgentSpec<I, O>', strategy = Closure.DELEGATE_FIRST) Closure body) {
        GraphAgentSpec<I, O> spec = null
        Graph<I, O> graph = Graph.builder().inputType(input).outputType(output).build { Graph.GraphBuilder<I, O> gb ->
            spec = new GraphAgentSpec<I, O>(gb)
            run(gb, spec, body)
        }
        def builder = GraphAgent.builder(graph)
        spec.configure(builder)
        builder.build()
    }

    /** An agent whose graph has a chat model and tools available to its nodes. */
    static <I, O> ModelGraphAgent<I, O> modelGraphAgent(ChatModel chatModel, Class<I> input, Class<O> output,
            @DelegatesTo(type = 'agentdsl.ModelGraphAgentSpec<I, O>', strategy = Closure.DELEGATE_FIRST) Closure body) {
        ModelGraphAgentSpec<I, O> spec = null
        Graph<I, O> graph = Graph.builder().inputType(input).outputType(output).build { Graph.GraphBuilder<I, O> gb ->
            spec = new ModelGraphAgentSpec<I, O>(gb)
            run(gb, spec, body)
        }
        def builder = ModelGraphAgent.builder(graph, chatModel)
        spec.configure(builder)
        builder.build()
    }

    /** A text-in, text-out model agent. */
    static ModelGraphAgent<String, String> modelGraphAgent(ChatModel chatModel,
            @DelegatesTo(type = 'agentdsl.ModelGraphAgentSpec<String, String>', strategy = Closure.DELEGATE_FIRST) Closure body) {
        modelGraphAgent(chatModel, String, String, body)
    }

    private static void run(Graph.GraphBuilder gb, Object spec, @DelegatesTo(strategy = Closure.DELEGATE_FIRST) Closure body) {
        def code = (Closure) body.clone()
        code.delegate = spec
        code.resolveStrategy = Closure.DELEGATE_FIRST
        WiringExtensions.building(gb) { code.call() }
    }
}

/** The receiver of a {@code graphAgent} block. */
@CompileStatic
class GraphAgentSpec<I, O> {
    protected final Graph.GraphBuilder<I, O> builder
    private final List<Closure> customizers = []

    GraphAgentSpec(Graph.GraphBuilder<I, O> builder) {
        this.builder = builder
    }

    Node<I, I> getStart() { builder.start }

    Node<O, O> getEnd() { builder.end }

    /** A node whose body receives the input and, optionally, the execution context. */
    <T, R> Node<T, R> node(String name, Class<T> input, Class<R> output,
            @ClosureParams(value = FromString, options = ['T', 'T,org.springframework.ai.agent.ExecutionContext']) Closure<R> body) {
        AgentNodes.builder(name).inputType(input).outputType(output)
            .action(asAction(body) as BiFunction<T, ExecutionContext, R>).build()
    }

    <T, R> Node<T, R> subAgent(String name, Agent<T, R> agent) {
        AgentNodes.subAgent(name, agent)
    }

    <T, R> Node<T, R> subgraph(String name, Graph<T, R> graph) {
        AgentNodes.subgraph(name, graph)
    }

    /** Pauses the run; the closure turns the node's input into the payload shown to a human. */
    <T, R> Node<T, R> interrupt(String name, Class<T> input, Class<R> output, Closure<?> payload) {
        AgentNodes.interrupt(name, input, output, payload as Function<T, ?>)
    }

    <T, R> Node<T, List<R>> parallel(String name, SelectionPolicy<R> policy, List<Node<T, R>> branches) {
        AgentNodes.parallel(name, branches, policy)
    }

    <T, R> Node<T, List<R>> parallel(String name, List<Node<T, R>> branches) {
        AgentNodes.parallel(name, branches, SelectionPolicy.<R>all())
    }

    void name(String name) { customizers << { AbstractAgentBuilder b -> b.name(name) } }

    void description(String description) { customizers << { AbstractAgentBuilder b -> b.description(description) } }

    void enable(Feature feature) { customizers << { AbstractAgentBuilder b -> b.enable(feature) } }

    void listener(AgentListener<?> listener) { customizers << { AbstractAgentBuilder b -> b.listener(listener) } }

    protected void customize(Closure customizer) { customizers << customizer }

    void configure(AbstractAgentBuilder agentBuilder) {
        customizers.each { it.call(agentBuilder) }
    }

    protected static <T, C, R> BiFunction<T, C, R> asAction(Closure<R> body) {
        body.maximumNumberOfParameters > 1
            ? { T input, C ctx -> body.call(input, ctx) } as BiFunction<T, C, R>
            : { T input, C ctx -> body.call(input) } as BiFunction<T, C, R>
    }
}

/** The receiver of a {@code modelGraphAgent} block: everything in a graph agent plus a model and tools. */
@CompileStatic
class ModelGraphAgentSpec<I, O> extends GraphAgentSpec<I, O> {

    ModelGraphAgentSpec(Graph.GraphBuilder<I, O> builder) {
        super(builder)
    }

    /** A node whose body receives the input and, optionally, a context that can call the model. */
    @Override
    <T, R> Node<T, R> node(String name, Class<T> input, Class<R> output,
            @ClosureParams(value = FromString, options = ['T', 'T,org.springframework.ai.agent.ModelExecutionContext']) Closure<R> body) {
        AgentNodes.builder(name).inputType(input).outputType(output)
            .actionWithModel(asAction(body) as BiFunction<T, ModelExecutionContext, R>).build()
    }

    /** The standard loop: send the input, run any tools the model asks for, repeat until it answers. */
    Node<String, String> toolCallLoop(String name = 'toolCallLoop') {
        AgentNodes.subgraph(name, ToolCallLoop.create())
    }

    /** As {@link #toolCallLoop(String)} but the final answer is parsed into the given type. */
    <R> Node<String, R> toolCallLoop(Class<R> output, String name = 'toolCallLoop') {
        AgentNodes.subgraph(name, ToolCallLoop.create(output))
    }

    void instructions(String instructions) {
        customize { ModelGraphAgentBuilder b -> b.instructions(instructions) }
    }

    void tools(Object... tools) {
        customize { ModelGraphAgentBuilder b -> b.tools(tools) }
    }
}
