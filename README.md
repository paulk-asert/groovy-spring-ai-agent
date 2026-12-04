# groovy-spring-ai-agent

Examples of using [Spring AI Agent](https://github.com/spring-projects-experimental/spring-ai-agent)
0.8.0 (incubating) from Apache Groovy 6, with a small prototype Groovy DSL and an
A2A round trip to an Apache Camel route.

This is the companion repo for the blog post
[Building AI Agents with Groovy and Spring AI Agent](https://groovy.apache.org/blog/groovy-spring-ai-agent).

The DSL here is a sketch of what is possible, not a finished library. It covers
the parts the examples need and has had none of the hardening the project's own
Kotlin DSL is getting.

## Versions

| | |
|---|---|
| Groovy | 6.0.1 |
| Spring AI Agent | 0.8.0 (`org.springframework.experimental.ai`) |
| Spring AI | 2.1.0 (Spring Framework 7.1, no Spring Boot needed) |
| Models | Ollama (`spring-ai-ollama`) or llmao (`spring-ai-openai`) |
| A2A Java SDK | 1.4.0.Final (pulled in by `spring-ai-agent-a2a-client`) |
| Apache Camel | 4.24.0 (`camel-a2a`, Preview) |
| Java | 17 for the agent code, 21 for the Camel subproject |

## Layout

- `dsl/` – the prototype DSL (`agentdsl`), packaged as a Groovy extension module
- `src/main/groovy/` – examples
- `camel-agent/` – a Camel route exposed as an A2A agent
- `scripts/hello.groovy` – a single-file `@Grab` version
- `card/` – source for the blog post's title image

## Running

```
./gradlew :run -Pmain=HelloAgent      # Java API from Groovy, scripted model
./gradlew :run -Pmain=DslHello        # the same agent with the DSL
./gradlew :run -Pmain=Guardrail       # conditional and transforming edges, @CompileStatic
./gradlew :run -Pmain=Approval        # human in the loop, file checkpoints, resume
./gradlew :run -Pmain=WhiskyAdvisor   # real model (Ollama or llmao), tools, typed result
./gradlew :run -Pmain=Streaming       # follow a run's events as they happen
./gradlew :run -Pmain=Parallel        # every available model asked at once with async/await
groovy --parameters scripts/hello.groovy

./gradlew :camel-agent:run            # in another terminal, then:
./gradlew :run -Pmain=RemoteCellar    # call the Camel route over A2A
./gradlew :run -Pmain=Sommelier       # model-backed agent plus the Camel agent in one graph
```

Use `:run`, not `run`: the bare name also starts the Camel agent.
The model-backed examples use local Ollama with `qwen3:8b` (override with `-Dmodel=...`).
If `LLMAO_API_KEY` is set they use [llmao](https://github.com/apache/tooling-llmao), the ASF LLM
gateway at `llm.apache.org`, instead (default model `qwen3.8-27b`, override with `LLMAO_MODEL`).
ASF committers can create a key under **My Keys** after signing in there.
The first four need no model at all, as they use `ScriptedChatModel`.

## The DSL

```groovy
def agent = modelGraphAgent(chatModel) {
    instructions 'You write one-line tasting notes.'

    def draft  = toolCallLoop('draft')
    def review = node('review', String, Review) { text -> new Review(!text.contains('best'), text) }
    def soften = node('soften', Review, String) { flagged, ctx ->
        ctx.call(new UserMessage('Rewrite that without superlatives.')).text
    }

    start >> draft >> review
    review.when { it.clean() }.via { it.text() } >> end
    review >> soften >> end
}
```

- `a >> b` adds an edge and returns `b`, so edges chain.
- `a.when { ... } >> b` is a conditional edge, `a.via { ... } >> b` a transforming one,
  and the two combine. A plain edge declared after a conditional one acts as the fallback.
- Nodes take their input and output classes as arguments.
- `remoteAgent(url)` wraps an A2A agent as a text-in, text-out `Agent`.

It is about 300 lines over the Java builders. The operators are extension methods
on `Node`, which find the graph being built through a thread-local.

## Findings

**Works as is**

- The Java API runs unchanged on Groovy 6.0.1 and Java 17. Closures coerce to the
  `Function`, `BiFunction` and `Consumer` parameters.
- Records work as structured output and as checkpointed state.
- `@Grab` works for a single-file script; first resolution took about 30 seconds.
- Checkpoints written by one agent instance were resumed by another.
- `agent.run(...)` streams by default. Its `events()` is a `Source`, read with a plain
  blocking loop; a Groovy `switch` on the event type stands in for Java's record patterns.
- Groovy's `async`/`await` runs several agents at once with no adapter code.

**Things to know**

- Tools need parameter names in the bytecode. Without `groovyOptions.parameters = true`
  (or `groovy --parameters`) a tool argument arrives as `null`, with no error.
- Edge types are checked by the compiler, not at run time. Under `@CompileStatic` a
  mis-typed `>>` is a compile error. In dynamic Groovy the same graph builds and runs,
  and an agent declared as returning `String` returned a `Review`.
- An extension method taking `Predicate<T>`, with `T` coming from the receiver's type
  arguments, did not give an implicit `it` its type under static compilation. Taking a
  `Closure` with `@ClosureParams(FirstParam.SecondGenericType)` did. Not yet checked
  against the Groovy issue tracker.
- An interrupt node's output is the value supplied on resume; its input is not passed on.
  `Approval` has the human reply with the (possibly amended) order for that reason.

**A2A between Spring AI Agent and Camel**

It works, with three adjustments:

1. Transport. Spring's client ships only the JSON-RPC transport and Camel's consumer
   defaults to HTTP+JSON, so the Camel endpoint needs `protocolBinding=JSONRPC`.
2. Agent card. The card Camel generates has no `supportedInterfaces`, and the A2A SDK
   client refuses it ("No server interface available in the AgentCard"). Supplying a
   card bean that names the interface fixes it.
3. Reply shape. Camel replies with a task whose answer is in the status message, with
   no artifacts. Spring's default output conversion wants exactly one artifact and
   fails with "Default conversion does not support more than one artifact result".
   A custom output converter that reads the last conversation message fixes it;
   `remoteAgent` does this.

**Not tried**

- Spring Boot, the A2A server module (exposing a Spring AI Agent to Camel's producer),
  sessions, parallel nodes with real branches.
- Virtual threads: the examples pin Java 17, where both Spring's `Source` and Groovy's
  `async` fall back to platform threads.
- Groovy 5.
