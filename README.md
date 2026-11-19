# Distributed Messaging Broker

**A push-based message broker built from scratch on Java RMI: publish/subscribe and load-balanced producer/consumer queues, tested as a real multi-process distributed system.**

![Java 21](https://img.shields.io/badge/Java-21-blue)
![Gradle](https://img.shields.io/badge/build-Gradle-02303A)
![JUnit 5](https://img.shields.io/badge/tests-JUnit%205-25A162)
![55 tests](https://img.shields.io/badge/tests-55%20passing-brightgreen)

Clients connect to a central broker, register, open named queues and exchange messages of any serializable Java type. The broker pushes every message to its receivers as soon as it arrives, so clients never have to ask for it. Producer/consumer queues send each message to the least-loaded consumer, which spreads the work.

It started as the course project for *Distributed Systems* at university, where it got a **10/10** and passed every test in the course's grading. It was later refactored into the codebase you see here.

## Highlights

- **Push delivery through RMI callbacks.** Clients are remote objects too: the broker calls into them to deliver, and each client keeps messages in a local inbox until the application polls them.
- **Two queue types.** `PUBSUB` delivers every message to every subscriber. `PRODCONS` delivers each message to exactly one consumer, the one with the fewest unacknowledged messages.
- **Load tracking with acknowledgements.** The broker counts pending messages per client. Applications acknowledge each message once they have processed it, and that feeds the load balancing.
- **Any payload, opaque to the broker.** Messages travel as serialized bytes, so the broker never needs, downloads or runs the payload's classes.
- **Thread-safe under concurrent clients**, with explicit, documented locking decisions.
- **Tested as a real distributed system.** Besides fast in-process tests, a system test suite starts the registry, the broker and every client as separate OS processes and drives them like a person at several terminals.

## Demo

Three terminals, three clients. `CL1` and `CL2` are consumers of the producer/consumer queue `Work`, and `CL3` is the producer. Lines starting with `>` are typed by the user; the console's prompt is omitted.

```text
── CL1 and CL2 (same steps in each) ───────────────────────────
> addClient
Registered with the broker
> createQueue
Enter the queue name and its type (PUBSUB or PRODCONS):
> Work PRODCONS
Queue "Work" of type PRODCONS is ready
> bind
Enter the queue name:
> Work
Bound to queue "Work"

── CL3: broadcast, so each consumer now has one pending message ──
> broadcastString
Broadcast string "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"

── CL2: process the broadcast and acknowledge it ─────────────
> poll
	queue "(broadcast)" message "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" class java.lang.String
> ack
Acknowledged one message

── CL3: CL2 is now the least loaded, so it gets the work ─────
> clientsQueueLength
Pending messages: CL1=1, CL2=0
> createQueue
Enter the queue name and its type (PUBSUB or PRODCONS):
> Work PRODCONS
Queue "Work" of type PRODCONS is ready
> sendString
Enter the queue name:
> Work
Sent string "BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB" to queue "Work"

── CL2 ───────────────────────────────────────────────────────
> poll
	queue "Work" message "BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB" class java.lang.String
```

## Architecture

```mermaid
flowchart LR
    subgraph clientProcess["Client process (one per client)"]
        app["Application<br/>(console, Sender, Receiver)"] --> mqClient["MQClient<br/>local inbox"]
    end

    registry[("RMI registry")]

    subgraph brokerProcess["Broker process"]
        broker["Broker"] --> queues["QueueImpl<br/>(one per queue)"]
        broker --> counter["PendingMessageCounter"]
        queues --> counter
    end

    broker -- "rebind as MQ" --> registry
    mqClient -- "lookup MQ" --> registry
    mqClient -- "addClient, createQueue, broadcast, ack" --> broker
    mqClient -- "bind, send" --> queues
    broker -. "deliver (callback)" .-> mqClient
    queues -. "deliver (callback)" .-> mqClient
```

The code is split into four Gradle modules:

| Module | Package | Role |
|---|---|---|
| `common` | `mqprot` | The remote contract: `MQSrv` (broker), `Queue`, `Client` and `QueueType`. Shared by both sides. |
| `broker` | `broker` | The broker process. `Broker` keeps the registered clients and the queues. `QueueImpl` is one queue, exported as its own remote object. `PendingMessageCounter` tracks each client's load. |
| `client` | `mq`, `apps` | `MQClient` is the client library: the application's API and, at the same time, the remote object the broker calls back. `apps` holds the interactive console and the example programs. |
| `system-tests` | `systemtest` | Starts every component as a separate process and checks what each one prints. |

What happens when a producer sends to a `PRODCONS` queue:

```mermaid
sequenceDiagram
    participant Producer
    participant Queue as QueueImpl (PRODCONS)
    participant Counter as PendingMessageCounter
    participant Consumer as Least-loaded consumer
    participant Broker

    Producer->>Queue: send(bytes)
    Queue->>Counter: findLeastLoaded(bound clients)
    Counter-->>Queue: consumer
    Queue->>Consumer: deliver("Work", bytes)  [RMI callback]
    Queue->>Counter: recordDeliveryTo(consumer)
    Queue-->>Producer: returns once delivered
    Note over Consumer: later, the application processes it
    Consumer->>Consumer: poll()
    Consumer->>Broker: ack(client)
    Broker->>Counter: acknowledge(client)
```

## Engineering challenges and design decisions

### Bidirectional RMI: clients are servers too
RMI is usually request/response from client to server. A push model reverses that: the broker must call the clients. So every `MQClient` is itself an exported remote object. The client passes itself to `addClient` or `bind`, and the broker gets back a stub it can call. As a result, every client process runs an RMI server, delivery happens on an RMI thread while the application polls on its own thread, and the inbox has to be synchronized between the two.

### Opaque payloads instead of remote code loading
Passing payloads as `Object` would force the broker's JVM to have the class of every message anyone might send. That is only possible by downloading code at run time from the senders, which is a security risk. Instead, senders serialize payloads into `byte[]`, the broker routes bytes it never inspects, and only receivers deserialize them, lazily, when they read the message. The trade-off is documented in the code: Java deserialization is only safe between trusted parties, and exposure to untrusted senders would need an `ObjectInputFilter`.

### Load-aware routing
`PRODCONS` queues pick the consumer with the fewest *pending* messages: delivered but not yet acknowledged. Polling does not acknowledge, because only the application knows when it has finished processing. The rules are explicit and tested. Ties go to the client that bound earliest. Registered clients start at zero. A client that consumes from a queue without registering is counted from its first delivery; in the original version, that case crashed with a `NullPointerException`. The load logic lives in its own `PendingMessageCounter`, shared by the broker and every queue, which also removed a circular dependency between `Broker` and `QueueImpl`.

### Concurrency
Any number of clients may call the broker at once, so every stateful method of `Broker`, `QueueImpl`, `PendingMessageCounter` and `MQClient` is `synchronized`. Two decisions are worth noting:
- **Delivery happens while holding the lock.** All receivers then see messages in the same order. The price is that one slow client delays the others, an accepted trade-off at this scale.
- **The counter never makes remote calls**, so its lock is always held briefly and the lock order (queue or broker first, then counter) has no cycles.

### RMI details the code documents rather than hides
- Collections returned to remote callers are copied, because RMI serializes the result *after* the method has released its lock, and because views such as `HashMap.values()` are not serializable.
- Exported objects are never serialized (their stubs travel instead), so their fields are `transient`.
- Stubs that point to the same remote object compare equal, which is what lets `contains` and map lookups work on clients.
- An exported object keeps RMI's threads alive, so programs end with an explicit `System.exit`.
- The registry needs the remote interfaces on its classpath, because registering the broker makes it deserialize a stub.

### Testing a distributed system
There are two layers, each with its own job:
- **In-process tests (45, about 2 s).** Registry, broker and clients share one JVM, but every call still goes through real RMI stubs. They cover each feature and the edge cases, and they are the fast feedback loop while changing code.
- **System tests (10, about 30 s).** Each component runs in its own process, started through the same scripts a person would use. Interactive consoles are driven through standard input. Each test replays a scenario from the course specification, one per feature, plus the Sender/Receiver example. Everything each process prints is saved to its own `.txt` file for inspection.

Synchronizing separate processes without flaky sleeps was the core difficulty. The tests wait for observable signals instead: the console's prompt reappearing means an operation has finished, and the registry listing the broker means the broker is up. Because delivery is a synchronous RMI callback, once an operation returns, its messages have already arrived.

### Refactoring code that already worked
The project was refactored after it had been graded. To change it safely, the tests came first: they pinned down the behaviour the course required. The refactoring then went one module at a time, keeping every test green after each step. The remote contract (`mqprot`) kept its method signatures throughout.

## Skills demonstrated

| Area | Where to look |
|---|---|
| Distributed systems | Push delivery over RMI callbacks, the factory pattern for remote queues, registry-based discovery |
| Concurrency | Synchronization strategy, lock ordering and delivery-ordering trade-offs in `Broker`, `QueueImpl` and `PendingMessageCounter` |
| Software design | Single-responsibility classes, removal of a circular dependency, a contract documented with Javadoc |
| Testing | Two test layers, a multi-process test harness, synchronization on observable output, characterization tests before refactoring |
| Security awareness | No remote code loading, documented limits of Java deserialization |
| Build and tooling | Gradle multi-module build, warning-free under `-Xlint:all`, shell scripts for deployment |
| Clean code | Explicit names, small methods, comments that explain *why*, consistent Google Java Style |

## Getting started

### Requirements
- JDK 21 or later, with `java` and `rmiregistry` on the `PATH`.
- A Unix-like shell. The scripts were developed and tested on Linux.

### Build

```bash
./gradlew installDist
```

### Run

Start each component in its own terminal, using the same port everywhere. The clients can also run on other machines: replace `localhost` with the broker's host.

```bash
scripts/start-registry.sh 54321
```

```bash
scripts/run-broker.sh 54321
```

```bash
scripts/run-client.sh InteractiveConsole CL1 localhost 54321
```

Open more consoles with other client names (`CL2`, `CL3`…) to watch messages travel between them. To try the example programs, start the receiver, and within 10 seconds start the sender:

```bash
scripts/run-client.sh Receiver receiver localhost 54321
```

```bash
scripts/run-client.sh Sender sender localhost 54321
```

### Console operations

| Operation | What it does |
|---|---|
| `getVersion` | Shows the broker's protocol version |
| `addClient` / `removeClient` | Registers this client with the broker, or unregisters it. Registered clients receive broadcasts. |
| `clientList` | Lists the registered clients |
| `broadcastString` | Sends a generated string (`AAAA…`, then `BBBB…`) to every registered client |
| `broadcastClass` | Creates an object of the class you name (such as `apps.Point`) and broadcasts it |
| `poll` | Shows the oldest received message, if any |
| `createQueue` | Creates a queue, or opens it if it already exists, given a name and a type: `PUBSUB` or `PRODCONS` |
| `queueList` | Lists every queue |
| `bind` / `unbind` | Subscribes this client to a queue it has opened, or unsubscribes it |
| `queueClientList` | Lists the clients bound to a queue |
| `sendString` / `sendClass` | Like the broadcast operations, but to one queue |
| `ack` | Tells the broker this client finished processing one message |
| `clientsQueueLength` | Shows each client's pending message count |

The console also reads commands from a file: `scripts/run-client.sh InteractiveConsole CL1 localhost 54321 < commands.txt`.

## Testing

```bash
./gradlew test                  # both layers
./gradlew :client:test          # in-process tests only (fast)
./gradlew :system-tests:test    # multi-process system tests only
```

After a system test run, the output of every process is in `system-tests/build/system-test-logs/<TestClass>/<testMethod>/`, one file per process: `registry.txt`, `broker.txt`, `CL1.txt` and so on.

## Project structure

```text
common/         remote contract shared by broker and clients (mqprot)
broker/         the broker process: Broker, QueueImpl, PendingMessageCounter
client/         client library (mq) and programs (apps): InteractiveConsole, Sender, Receiver
  src/test/     in-process tests, one class per feature
system-tests/   multi-process tests that replay the specification's scenarios
scripts/        start the registry, the broker and the clients
```

## Limitations and possible extensions

This is a teaching-scale broker, and these are its deliberate limits:

- **No persistence.** Messages live in memory, in the receivers' inboxes. If a client crashes, the messages it had not polled are lost.
- **No redelivery.** A message sent to a queue with no bound clients is discarded, and an unacknowledged message is never sent again. Acknowledgements only feed load balancing.
- **One broker.** It is a single point of failure and a throughput limit. Replication or partitioning would be the next step.
- **Trusted network only.** There is no authentication or encryption, and Java deserialization assumes trusted senders.
- **Synchronous delivery.** Senders wait until delivery completes, and a slow receiver slows everyone. Per-client delivery threads would decouple them at the cost of ordering guarantees.
