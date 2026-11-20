# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

A push-based message queue built on Java RMI (originally a university distributed-systems assignment, graded 10/10). It has been turned into an English-only portfolio project: every module is refactored and in English, and graded behaviour must be preserved. The README is the remaining piece of work.

The original assignment spec is `docs/mq-2025.html` (Spanish). It defines the API semantics, the 9 grading phases, and the terminal sessions of the interactive console for each phase — use it as the source of truth for behaviour. The console's output is now in English and worded differently, but each scenario must still reach the same outcome. `docs/` and `ejemplos_JavaRMI/` (the course's RMI examples: echo, chat callback, bank factory) are gitignored local reference material.

## Commands

Gradle multi-project build, Java 21 (`-Xlint:all`), JUnit 5 configured for every module. There are two test layers:

- **In-process tests** (`client/src/test/java/messaging/client/`, about 2 s): registry, broker and clients share one JVM, but every call still goes through RMI. One class per spec phase plus edge cases, built on `BrokerTestFixture`. Use these as the fast loop while changing code.
- **System tests** (`system-tests/`, about 30 s): registry, broker and every client run as separate processes started through `scripts/`, replaying the spec's terminal sessions (`SpecificationScenariosTest`) and the Sender/Receiver example. Each process's output is saved to `system-tests/build/system-test-logs/<TestClass>/<testMethod>/<process>.txt`. Run these before closing each step.

```bash
./gradlew installDist                       # build everything; the run scripts need this output
./gradlew test                              # both test layers
./gradlew :client:test                      # in-process tests only (fast)
./gradlew :system-tests:test                # multi-process system tests only
./gradlew :client:test --tests 'messaging.client.ProducerConsumerQueueTest.messageGoesToTheLeastLoadedClient'   # single test
```

Running the system locally (each in its own terminal, same port everywhere):

```bash
scripts/start-registry.sh 54321             # rmiregistry with common.jar on its classpath
scripts/run-broker.sh 54321                 # binds the broker as "MessageBroker"
scripts/run-client.sh InteractiveConsole CL1 localhost 54321   # interactive console (also accepts piped commands)
scripts/run-client.sh Receiver c1 localhost 54321   # waits 10s, then polls
scripts/run-client.sh Sender c2 localhost 54321
```

The registry must be started with `common.jar` on its classpath, because binding the broker makes it deserialize a stub implementing `messaging.protocol.MessageServer`.

## Architecture

All code lives under the root package `messaging`. Modules:

- **common** (`messaging.protocol`): the remote interfaces `MessageServer` (the broker), `MessageQueue`, `ClientCallback` (what the broker calls to deliver) and the `QueueType` enum (`PUBLISH_SUBSCRIBE`, `PRODUCER_CONSUMER`), plus the registry name `MessageServer.REGISTRY_NAME` (`"MessageBroker"`). This is the wire contract shared by broker and clients. Its names were deliberately changed from the assignment's originals (`MQSrv`, `Queue`, `Client`, `"MQ"`, `createQueue`, `clientsQueueLength`, `ack`…) to descriptive ones. The client library (`Client`, formerly `MQClient`) and the console operations use the same vocabulary.
- **broker** (`messaging.broker`): `Broker` implements `MessageServer` and is the single process that owns all state (clients, queues by name, per-client load). `QueueImpl` implements `MessageQueue` and is created by `Broker.openQueue` (factory pattern); each queue is its own exported RMI object. `PendingMessageCounter` (not remote) holds the per-client load and is shared by the broker and every queue, so queues need no reference to the broker.
- **client** (`messaging.client`, `messaging.apps`): `Client` is the client library and is also an exported RMI object implementing `ClientCallback`, so the broker can call back into it. `connect` throws `RemoteException`/`NotBoundException` when the registry or broker is unreachable. `Message` wraps (queue name, bytes) and deserializes on access (`getQueueName`, `getPayload`). `apps` holds the programs: `InteractiveConsole` (try every operation by hand), the `Sender`/`Receiver` example, `Point` (a user-defined payload class) and `MessageFormatter` (the shared one-line format for received messages).

Key design points that span files:

- **Push model with client-side buffering.** The broker never stores messages; it calls `Client.deliver(queue, bytes)` on the client's remote stub immediately. The client appends to a local FIFO, and the application drains it with the local `poll()`. Broadcasts are delivered with `queue == null`.
- **Opaque payloads.** Messages are `byte[]` serialized client-side (`Client.serializePayload`) so the broker never needs the payload classes (avoids RMI codebase downloading).
- **Load tracking for producer/consumer.** `PendingMessageCounter` counts messages delivered but not yet acknowledged, per client. Registered clients start at 0 on `addClient`; any other client is counted from its first delivery (until then it counts as 0). Every delivery (broadcast or queue) increments the count; the application calls `MessageServer.acknowledge(client)` after processing a message to decrement it. A `PRODUCER_CONSUMER` queue delivers each message to the least-loaded bound client (ties go to the earliest bound); `PUBLISH_SUBSCRIBE` delivers to all bound clients. `poll()` itself does not acknowledge.
- **`openQueue` semantics:** returns the existing queue if the name exists with the same type, `null` if it exists with a different type.
- **Concurrency:** remote methods can be called concurrently by many clients, so every stateful method in `Broker`, `QueueImpl`, `PendingMessageCounter` and `Client` is `synchronized`. Delivery happens while holding the broker's or the queue's lock, so all receivers see messages in the same order (a slow client delays the others). `PendingMessageCounter` never makes remote calls, which keeps its lock brief and the lock order free of cycles.

## Working agreement (human in the loop)

- **Explain before changing.** Before any change to the repository, explain what will change and why, then wait for the user's explicit permission. After the change, present the result for the user to validate before moving on.
- Work incrementally, one small step at a time. Never chain several steps on one approval.
- **Never commit.** Don't run `git commit`, `git push` or anything else that creates history. The user makes every commit themselves.
- Behaviour that passed the course's grading must keep working. Every change must leave `./gradlew test` green. The expected outputs in `docs/mq-2025.html` define correct behaviour.
- Everything ends up in English: identifiers, comments, console output, docs and commit messages.
- The `messaging.protocol` interfaces are the contract between broker and clients. Change their names or signatures only when the user explicitly decides to.

## Code guidelines

The guiding principle: **code is optimized for someone reading it for the first time.** It must explain itself and assume nothing implicit. Keep it simple and straightforward (KISS). Add an abstraction only when it removes complexity, never in anticipation of future needs.

Reference style: **Google Guava** (design and API clarity) together with the **Google Java Style Guide** (formatting), and the principles of *Effective Java*.

### Naming
- Use full, descriptive English names that state intent, such as `pendingMessageCountByClient`, `findLeastLoadedClient` or `boundClients`. Avoid abbreviations (`cl`, `srv`, `q`, `aux`, `tam`) except for conventional loop indices.
- Methods are verbs (`deliverToAllSubscribers`), booleans read as predicates (`isRegistered`), and collections are plural nouns.

### Functions and classes
- Small methods with one responsibility each. If a method needs a comment to separate its phases, split it.
- Fields are `private` and `final` wherever possible. Classes and members get the narrowest visibility that works.
- Use `@Override` on every interface method implementation.
- One top-level class per file. Member order: constants, fields, constructors, public/remote API, private helpers.

### Comments
- Comments explain *why*: design decisions, technical constraints and non-obvious solutions. Don't restate what the code says.
- Document constraints explicitly. Examples: RMI requires serializable return values, so return `new ArrayList<>(map.values())` and not the map's view. Remote stubs are compared by `equals` on the remote reference. Why a method is `synchronized`.
- Public types and remote methods get Javadoc that states the contract, including null returns and side effects.
- Separate the logical sections of a longer class visually, always in this form:
  ```java
  // ---------------------------------------------------------------------------
  // Queue management
  // ---------------------------------------------------------------------------
  ```

### Formatting
- Google Java Style: 2-space indentation, 100-column limit, braces on every `if`/`for`/`while`, and one statement per line.
- No wildcard imports. Static imports come first, then all other imports in ASCII order. Remove unused imports.
- Keep the build free of warnings under `-Xlint:all`.

### Tests
- In-process tests start an RMI registry on a free port and a real broker inside the test JVM, then drive real `Client` instances.
- System tests drive `messaging.apps.InteractiveConsole` through stdin with `ConsoleSession`, one operation at a time. After each operation they wait for the prompt to reappear: the console itself would read lines typed early, but other consoles must only act once this operation has taken effect. Readiness of the registry and the broker is detected by polling the registry.
- Every string the system tests expect the programs to print is in `ConsoleText`. When program output changes, update it there.
- Delivery is a synchronous RMI callback (`send`/`broadcast` return only after `deliver` returns), so once a command has returned, its messages have arrived. Don't use fixed sleeps.
- Test names describe behaviour, for example `producerConsumerQueueDeliversToLeastLoadedClient`.
