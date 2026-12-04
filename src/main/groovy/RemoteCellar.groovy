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

// Calls the Camel route in camel-agent over A2A. Start it first: ./gradlew :camel-agent:run

def stock = remoteAgent('http://localhost:8085')
println "Found agent '$stock.name': $stock.description"

def answer = stock.result('How much Glenfiddich do we have?').output()
println answer
assert answer == '12 bottles of Glenfiddich in stock'
