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

import org.apache.camel.builder.RouteBuilder
import org.apache.camel.component.a2a.model.AgentCard
import org.apache.camel.component.a2a.model.SupportedInterface
import org.apache.camel.main.Main

// An A2A agent that is just a Camel route: no model, only a lookup.
// ./gradlew :camel-agent:run   then   curl localhost:8085/.well-known/agent-card.json

class CellarAgent extends RouteBuilder {
    static final STOCK = [Laphroaig: 3, Ardbeg: 0, Macallan: 1, Glenfiddich: 12, Auchentoshan: 5]

    void configure() {
        from('a2a:cellar-stock?description=Reports how many bottles of a distillery are in the cellar&protocolBinding=JSONRPC&validateAuth=false&agentCard=#cellarCard')
            .process { exchange ->
                def question = exchange.message.getBody(String)
                def name = STOCK.keySet().find { question.toLowerCase().contains(it.toLowerCase()) }
                exchange.message.body = name ? "${STOCK[name]} bottles of $name in stock" : 'No such distillery in the cellar'
            }
    }

    static void main(String[] args) {
        def main = new Main()
        main.addInitialProperty('camel.server.enabled', 'true')
        main.addInitialProperty('camel.server.port', '8085')
        // the generated card names no server interface, which A2A clients need to find the agent
        main.bind('cellarCard', AgentCard.builder()
            .setSupportedInterfaces([new SupportedInterface(url: 'http://localhost:8085', protocolBinding: 'JSONRPC', protocolVersion: '1.0')])
            .build())
        main.configure().addRoutesBuilder(new CellarAgent())
        main.run(args)
    }
}
