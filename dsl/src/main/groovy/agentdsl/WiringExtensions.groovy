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
import groovy.transform.stc.FirstParam
import org.springframework.ai.graph.Graph
import org.springframework.ai.graph.Node

import java.util.function.Function
import java.util.function.Predicate

/**
 * Extension methods that let nodes be wired with operators inside a DSL block:
 * <pre>
 * start >> loop >> review
 * review.when { it.ok } >> end
 * review.via { it.text } >> retry
 * </pre>
 * Edges are added to whichever graph is currently being built on this thread.
 */
@CompileStatic
class WiringExtensions {
    private static final ThreadLocal<Deque<Graph.GraphBuilder>> CURRENT =
        ThreadLocal.withInitial { new ArrayDeque<Graph.GraphBuilder>() as Deque<Graph.GraphBuilder> }

    static <V> V building(Graph.GraphBuilder builder, Closure<V> body) {
        CURRENT.get().push(builder)
        try {
            body.call()
        } finally {
            CURRENT.get().pop()
        }
    }

    static Graph.GraphBuilder current() {
        def builder = CURRENT.get().peek()
        if (builder == null) throw new IllegalStateException('Nodes can only be wired inside a graph or agent block')
        builder
    }

    /** {@code a >> b} adds an unconditional edge and returns {@code b} so that edges chain. */
    static <S, T, R> Node<T, R> rightShift(Node<S, T> self, Node<T, R> next) {
        current().edge(self, next)
        next
    }

    /** {@code a.when { ... } >> b} follows the edge only when the predicate holds for a's output. */
    static <S, T> Route<T, T> when(Node<S, T> self,
            @ClosureParams(FirstParam.SecondGenericType) Closure<Boolean> condition) {
        new Route<T, T>(self, condition as Predicate<T>, null)
    }

    /** {@code a.via { ... } >> b} converts a's output on the way to b. */
    static <S, T, R> Route<T, R> via(Node<S, T> self,
            @ClosureParams(FirstParam.SecondGenericType) Closure<R> transformer) {
        new Route<T, R>(self, null, transformer as Function<T, R>)
    }
}

/** A pending edge: a source node plus an optional condition and transformation. */
@CompileStatic
class Route<F, T> {
    final Node<?, F> source
    final Predicate<F> condition
    final Function<F, T> transformer

    Route(Node<?, F> source, Predicate<F> condition, Function<F, T> transformer) {
        this.source = source
        this.condition = condition
        this.transformer = transformer
    }

    <R> Route<F, R> via(Function<F, R> transformer) {
        new Route<F, R>(source, condition, transformer)
    }

    <R> Node<T, R> rightShift(Node<T, R> next) {
        def builder = WiringExtensions.current()
        if (transformer == null) {
            builder.conditionalEdge(source, (Node) next, condition)
        } else if (condition == null) {
            builder.transformingEdge(source, next, transformer)
        } else {
            builder.edge(source, next, condition, transformer)
        }
        next
    }
}
