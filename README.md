# Distributed Messaging Broker

[![CI](https://github.com/dani-guti1/distributed-messaging-broker/actions/workflows/ci.yml/badge.svg)](https://github.com/dani-guti1/distributed-messaging-broker/actions/workflows/ci.yml)

A message broker for Java applications, built on Java RMI. Clients connect to a central broker, open named queues and exchange messages of any serializable type. The broker pushes each message to its receivers as soon as it arrives, and supports broadcast communication, publish/subscribe queues as well as producer/consumer queues balanced by load.

## How it works

- **Broker and clients.** The broker is a single process that registers itself in an RMI registry under the name `MessageBroker`. Clients look it up there and call it through RMI.
- **Push delivery.** The broker does not store messages. It delivers each message right away by calling back into the receiving client, which keeps it in a local inbox until the application calls `poll()`.
- **Broadcast.** A broadcast reaches every client registered with `addClient`, the sender included.
- **Queues.** Queues are created on demand by name. Creating a queue that already exists with the same type opens it instead. Clients `bind` to a queue to receive its messages. There are two types:
  - `PUBLISH_SUBSCRIBE` (publish/subscribe): every message goes to every bound client.
  - `PRODUCER_CONSUMER` (producer/consumer): every message goes to exactly one bound client, the one with the fewest pending messages.
- **Pending messages and acknowledgements.** The broker counts, for each client, the messages delivered to it that it has not acknowledged yet. An application calls `acknowledge` once it has processed a message. Polling alone does not acknowledge it. These counts are what `PRODUCER_CONSUMER` queues use to choose a receiver.

## Architecture

The project has four Gradle modules:

| Module | Package | Contents |
|---|---|---|
| `common` | `messaging.protocol` | The remote interfaces shared by both sides: `MessageServer` (the broker), `MessageQueue`, `ClientCallback` (what the broker calls to deliver) and the `QueueType` enum |
| `broker` | `messaging.broker` | The broker process. `Broker` keeps the registered clients and the queues. `QueueImpl` is one queue, exported as its own remote object. `PendingMessageCounter` keeps each client's pending count. |
| `client` | `messaging.client`, `messaging.apps` | `Client`, the client library, which also acts as the remote object the broker calls back, and `Message`. `apps` contains an interactive console and two example programs. |
| `system-tests` | `messaging.systemtest` | Tests that run every component as a separate process |

```mermaid
flowchart LR
    subgraph clientProcess["Client process (one per client)"]
        app["Application"] --> client["Client<br/>local inbox"]
    end

    registry[("RMI registry")]

    subgraph brokerProcess["Broker process"]
        broker["Broker"] --> queues["QueueImpl<br/>(one per queue)"]
        broker --> counter["PendingMessageCounter"]
        queues --> counter
    end

    broker -- "rebind as MessageBroker" --> registry
    client -- "lookup MessageBroker" --> registry
    client -- "addClient, openQueue, broadcast, acknowledge" --> broker
    client -- "bind, send" --> queues
    broker -. "deliver (callback)" .-> client
    queues -. "deliver (callback)" .-> client
```

Sending a message to a `PRODUCER_CONSUMER` queue:

```mermaid
sequenceDiagram
    participant Producer
    participant Queue as QueueImpl (PRODUCER_CONSUMER)
    participant Counter as PendingMessageCounter
    participant Consumer as Least-loaded consumer
    participant Broker

    Producer->>Queue: send(bytes)
    Queue->>Counter: findLeastLoaded(bound clients)
    Counter-->>Queue: consumer
    Queue->>Consumer: deliver("Work", bytes)
    Queue->>Counter: recordDeliveryTo(consumer)
    Queue-->>Producer: returns once delivered
    Consumer->>Consumer: poll()
    Consumer->>Broker: acknowledge(client)
    Broker->>Counter: acknowledge(client)
```

## Getting started

### Requirements

- JDK 21 or later, with `java` and `rmiregistry` on the `PATH`.
- A Unix-like shell for the scripts in `scripts/` (developed on Linux).

### Build

```bash
./gradlew installDist
```

### Run

Start each component in its own terminal, with the same registry port everywhere. Clients can also run on other machines: use the broker's host name instead of `localhost`.

```bash
scripts/start-registry.sh 54321
```

```bash
scripts/run-broker.sh 54321
```

```bash
scripts/run-client.sh InteractiveConsole CL1 localhost 54321
```

Start more consoles with other client names (`CL2`, `CL3`…) to send messages between them.

The `client` module also includes an example pair of programs. `Receiver` subscribes to two queues, waits 10 seconds and prints what it received. `Sender` sends one message of each kind. Start the receiver first:

```bash
scripts/run-client.sh Receiver receiver localhost 54321
```

```bash
scripts/run-client.sh Sender sender localhost 54321
```

## Example session

Three consoles. `CL1` and `CL2` consume from the producer/consumer queue `Work`, and `CL3` produces. Lines starting with `>` are typed by the user; the prompt is omitted.

```text
── CL1 and CL2 (same steps in each) ─────────────────────────
> addClient
Registered with the broker
> openQueue
Enter the queue name and its type (PUBLISH_SUBSCRIBE or PRODUCER_CONSUMER):
> Work PRODUCER_CONSUMER
Queue "Work" of type PRODUCER_CONSUMER is ready
> bind
Enter the queue name:
> Work
Bound to queue "Work"

── CL3: a broadcast leaves one pending message in each consumer ──
> broadcastString
Broadcast string "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"

── CL2: processes the broadcast and acknowledges it ──────────
> poll
	queue "(broadcast)" message "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" class java.lang.String
> acknowledge
Acknowledged one message

── CL3: CL2 now has fewer pending messages, so it gets the next one ──
> pendingMessageCounts
Pending messages: CL1=1, CL2=0
> openQueue
Enter the queue name and its type (PUBLISH_SUBSCRIBE or PRODUCER_CONSUMER):
> Work PRODUCER_CONSUMER
Queue "Work" of type PRODUCER_CONSUMER is ready
> sendString
Enter the queue name:
> Work
Sent string "BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB" to queue "Work"

── CL2 ───────────────────────────────────────────────────────
> poll
	queue "Work" message "BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB" class java.lang.String
```

## Console operations

| Operation | Description |
|---|---|
| `getProtocolVersion` | Shows the broker's protocol version |
| `addClient` / `removeClient` | Registers this client with the broker, or unregisters it. Registered clients receive broadcasts. |
| `registeredClients` | Lists the registered clients |
| `broadcastString` | Broadcasts a generated string: `AAAA…` the first time, then `BBBB…`, and so on |
| `broadcastClass` | Creates an object of the given class (for example `messaging.apps.Point`) and broadcasts it |
| `poll` | Shows the oldest received message, if there is one |
| `openQueue` | Creates or opens a queue, given its name and type (`PUBLISH_SUBSCRIBE` or `PRODUCER_CONSUMER`) |
| `queueList` | Lists all queues |
| `bind` / `unbind` | Subscribes this client to a queue opened in this console, or unsubscribes it |
| `boundClients` | Lists the clients bound to a queue |
| `sendString` / `sendClass` | Like the broadcast operations, but to a single queue |
| `acknowledge` | Acknowledges one processed message |
| `pendingMessageCounts` | Shows the pending message count of each client |

The console also accepts commands from a file, one per line:

```bash
scripts/run-client.sh InteractiveConsole CL1 localhost 54321 < commands.txt
```

## Using the client library

An application creates a `Client`, connects to the broker and then uses the remote interfaces in `messaging.protocol`. Payloads are serialized with `serializePayload`, and received messages are deserialized when `getPayload()` is called.

Producer:

```java
Client client = new Client("producer");
MessageServer broker = client.connect("localhost", "54321");

MessageQueue work = broker.openQueue("Work", QueueType.PRODUCER_CONSUMER);
work.send(client.serializePayload("resize image 42"));
```

Consumer:

```java
Client client = new Client("worker-1");
MessageServer broker = client.connect("localhost", "54321");
broker.addClient(client);

MessageQueue work = broker.openQueue("Work", QueueType.PRODUCER_CONSUMER);
work.bind(client);

Message message = client.poll();  // null if nothing has arrived yet
if (message != null) {
  Object task = message.getPayload();
  // ... process the task ...
  broker.acknowledge(client);
}
```

`Client` is an exported RMI object, which keeps the JVM running, so programs end with `System.exit`. `Sender` and `Receiver` in `client/src/main/java/messaging/apps/` are complete examples.

## Design notes

- **Messages travel as bytes.** If the broker received payloads as objects, it would need the class of every payload anyone might send, which would mean downloading code from clients at run time. With serialized bytes, the broker never inspects payloads and only receivers need their classes. Java deserialization is only safe between trusted parties.
- **Choosing a consumer.** A `PRODUCER_CONSUMER` queue picks the bound client with the fewest pending messages. Ties go to the client that bound first. Registered clients start counting at zero. A client that consumes from a queue without registering is counted from its first delivery.
- **Concurrency and ordering.** Remote methods may be called by many clients at once, so every stateful method of `Broker`, `QueueImpl`, `PendingMessageCounter` and `Client` is `synchronized`. Messages are delivered while holding the broker's or the queue's lock. That way all receivers see messages in the same order, at the cost of one slow client delaying the others. `PendingMessageCounter` never makes remote calls, so its lock is held only briefly.
- **RMI details.**
  - Collections returned to remote callers are copies, because RMI serializes the return value after the method has released its lock.
  - Fields of exported objects are `transient`, because the stub travels instead of the object.
  - The registry needs `common.jar` on its classpath, because registering the broker makes it load the broker's stub, which implements `messaging.protocol.MessageServer`. `scripts/start-registry.sh` sets that up.

## Testing

```bash
./gradlew test                  # all tests
./gradlew :client:test          # in-process tests only (a few seconds)
./gradlew :system-tests:test    # multi-process system tests only (about 30 seconds)
```

There are two kinds of test:

- **In-process tests** (`client/src/test/java/messaging/client/`): the registry, the broker and the clients run in the test JVM, but every call goes through RMI. They cover each operation and its edge cases.
- **System tests** (`system-tests/`): the registry, the broker and each client run as separate processes, started with the scripts in `scripts/`. The tests drive interactive consoles through standard input and check what each process prints. They replay the scenarios of the original assignment and the Sender/Receiver example. Instead of fixed delays, they wait for signals: the console prompt reappearing, or the broker showing up in the registry.

After a system test run, the output of each process is saved in `system-tests/build/system-test-logs/<TestClass>/<testMethod>/`, one file per process: `registry.txt`, `broker.txt`, `CL1.txt` and so on.

## Project structure

```text
common/         remote interfaces shared by the broker and the clients
broker/         broker process
client/         client library (messaging.client), console and example programs (messaging.apps), in-process tests
system-tests/   multi-process tests
scripts/        scripts that start the registry, the broker and the clients
```

## Limitations

- Messages are kept only in memory, in the receivers' inboxes. Messages a client had not polled are lost if it stops.
- A message sent to a queue with no bound clients is discarded, and unacknowledged messages are never sent again.
- There is a single broker, with no replication.
- There is no authentication or encryption. The system assumes a trusted network.
- Delivery is synchronous: a sender waits until its message has been delivered.

## Background

Originally developed as the course project for Distributed Systems (graded 10/10).

## License

Released under the [MIT License](LICENSE).
