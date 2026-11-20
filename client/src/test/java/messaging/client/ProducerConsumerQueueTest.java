package messaging.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import messaging.protocol.MessageQueue;
import messaging.protocol.QueueType;
import org.junit.jupiter.api.Test;

/**
 * Phase 9 of the spec: a producer/consumer queue delivers each message to exactly one bound
 * client, the one with the fewest pending (unacknowledged) messages.
 */
class ProducerConsumerQueueTest extends BrokerTestFixture {

  /** The exact three-client scenario from the spec, phase 9. */
  @Test
  void messageGoesToTheLeastLoadedClient() throws Exception {
    Client first = connectAndAddClient("CL1");
    Client second = connectAndAddClient("CL2");
    Client producer = connectClient("CL3");
    for (Client consumer : new Client[] {first, second}) {
      broker.openQueue("Q1", QueueType.PUBLISH_SUBSCRIBE).bind(consumer);
      broker.openQueue("Q2", QueueType.PRODUCER_CONSUMER).bind(consumer);
    }
    MessageQueue publishSubscribe = broker.openQueue("Q1", QueueType.PUBLISH_SUBSCRIBE);
    MessageQueue producerConsumer = broker.openQueue("Q2", QueueType.PRODUCER_CONSUMER);

    broker.broadcast(serialize(producer, "AAAA"));
    publishSubscribe.send(serialize(producer, "BBBB"));
    assertNextMessage(second, null, "AAAA");
    broker.acknowledge(second);
    assertEquals(Map.of("CL1", 2, "CL2", 1), pendingMessageCountsByClientName());

    producerConsumer.send(serialize(producer, "CCCC"));

    assertNextMessage(first, null, "AAAA");
    assertNextMessage(first, "Q1", "BBBB");
    assertInboxEmpty(first);
    assertNextMessage(second, "Q1", "BBBB");
    assertNextMessage(second, "Q2", "CCCC");
    assertInboxEmpty(second);
  }

  @Test
  void eachMessageReachesExactlyOneClient() throws Exception {
    Client first = connectAndAddClient("CL1");
    Client second = connectAndAddClient("CL2");
    MessageQueue queue = broker.openQueue("Work", QueueType.PRODUCER_CONSUMER);
    queue.bind(first);
    queue.bind(second);

    queue.send(serialize(first, "job"));

    // Both clients are equally loaded, so either may get it, but only one of them.
    int totalPending = 0;
    for (int pending : pendingMessageCountsByClientName().values()) {
      totalPending += pending;
    }
    assertEquals(1, totalPending);
  }

  @Test
  void loadIsSpreadEvenlyWhenNobodyAcknowledges() throws Exception {
    Client first = connectAndAddClient("CL1");
    Client second = connectAndAddClient("CL2");
    Client third = connectAndAddClient("CL3");
    MessageQueue queue = broker.openQueue("Work", QueueType.PRODUCER_CONSUMER);
    queue.bind(first);
    queue.bind(second);
    queue.bind(third);

    for (int job = 0; job < 6; job++) {
      queue.send(serialize(first, "job " + job));
    }

    assertEquals(Map.of("CL1", 2, "CL2", 2, "CL3", 2), pendingMessageCountsByClientName());
  }

  @Test
  void acknowledgingMakesAClientEligibleAgain() throws Exception {
    Client fast = connectAndAddClient("Fast");
    Client slow = connectAndAddClient("Slow");
    MessageQueue queue = broker.openQueue("Work", QueueType.PRODUCER_CONSUMER);
    queue.bind(fast);
    queue.bind(slow);
    broker.broadcast(serialize(fast, "warm-up"));
    // Both clients now have one pending message. Only the fast one finishes it.
    fast.poll();
    broker.acknowledge(fast);

    queue.send(serialize(fast, "job"));

    assertNextMessage(fast, "Work", "job");
    assertEquals(Map.of("Fast", 1, "Slow", 1), pendingMessageCountsByClientName());
  }

  @Test
  void unregisteredConsumerIsCountedFromItsFirstDelivery() throws Exception {
    Client unregistered = connectClient("Unregistered");
    MessageQueue queue = broker.openQueue("Work", QueueType.PRODUCER_CONSUMER);
    queue.bind(unregistered);

    queue.send(serialize(unregistered, "job"));

    assertNextMessage(unregistered, "Work", "job");
    assertEquals(Map.of("Unregistered", 1), pendingMessageCountsByClientName());
  }

  @Test
  void unregisteredConsumerWithNothingPendingCountsAsIdle() throws Exception {
    Client busy = connectAndAddClient("Busy");
    Client unregistered = connectClient("Unregistered");
    MessageQueue queue = broker.openQueue("Work", QueueType.PRODUCER_CONSUMER);
    queue.bind(busy);
    queue.bind(unregistered);
    broker.broadcast(serialize(busy, "keeps Busy busy"));

    queue.send(serialize(busy, "job"));

    assertNextMessage(unregistered, "Work", "job");
  }

  @Test
  void sendingToAQueueWithoutConsumersDeliversNothing() throws Exception {
    Client client = connectAndAddClient("CL1");
    MessageQueue queue = broker.openQueue("Work", QueueType.PRODUCER_CONSUMER);

    queue.send(serialize(client, "nobody works"));

    assertInboxEmpty(client);
    assertEquals(Map.of("CL1", 0), pendingMessageCountsByClientName());
  }
}
