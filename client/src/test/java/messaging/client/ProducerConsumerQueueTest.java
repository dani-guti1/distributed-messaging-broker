package messaging.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import messaging.protocol.Queue;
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
    MQClient first = connectAndAddClient("CL1");
    MQClient second = connectAndAddClient("CL2");
    MQClient producer = connectClient("CL3");
    for (MQClient consumer : new MQClient[] {first, second}) {
      broker.createQueue("Q1", QueueType.PUBSUB).bind(consumer);
      broker.createQueue("Q2", QueueType.PRODCONS).bind(consumer);
    }
    Queue publishSubscribe = broker.createQueue("Q1", QueueType.PUBSUB);
    Queue producerConsumer = broker.createQueue("Q2", QueueType.PRODCONS);

    broker.broadcast(serialize(producer, "AAAA"));
    publishSubscribe.send(serialize(producer, "BBBB"));
    assertNextMessage(second, null, "AAAA");
    broker.ack(second);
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
    MQClient first = connectAndAddClient("CL1");
    MQClient second = connectAndAddClient("CL2");
    Queue queue = broker.createQueue("Work", QueueType.PRODCONS);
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
    MQClient first = connectAndAddClient("CL1");
    MQClient second = connectAndAddClient("CL2");
    MQClient third = connectAndAddClient("CL3");
    Queue queue = broker.createQueue("Work", QueueType.PRODCONS);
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
    MQClient fast = connectAndAddClient("Fast");
    MQClient slow = connectAndAddClient("Slow");
    Queue queue = broker.createQueue("Work", QueueType.PRODCONS);
    queue.bind(fast);
    queue.bind(slow);
    broker.broadcast(serialize(fast, "warm-up"));
    // Both clients now have one pending message. Only the fast one finishes it.
    fast.poll();
    broker.ack(fast);

    queue.send(serialize(fast, "job"));

    assertNextMessage(fast, "Work", "job");
    assertEquals(Map.of("Fast", 1, "Slow", 1), pendingMessageCountsByClientName());
  }

  @Test
  void unregisteredConsumerIsCountedFromItsFirstDelivery() throws Exception {
    MQClient unregistered = connectClient("Unregistered");
    Queue queue = broker.createQueue("Work", QueueType.PRODCONS);
    queue.bind(unregistered);

    queue.send(serialize(unregistered, "job"));

    assertNextMessage(unregistered, "Work", "job");
    assertEquals(Map.of("Unregistered", 1), pendingMessageCountsByClientName());
  }

  @Test
  void unregisteredConsumerWithNothingPendingCountsAsIdle() throws Exception {
    MQClient busy = connectAndAddClient("Busy");
    MQClient unregistered = connectClient("Unregistered");
    Queue queue = broker.createQueue("Work", QueueType.PRODCONS);
    queue.bind(busy);
    queue.bind(unregistered);
    broker.broadcast(serialize(busy, "keeps Busy busy"));

    queue.send(serialize(busy, "job"));

    assertNextMessage(unregistered, "Work", "job");
  }

  @Test
  void sendingToAQueueWithoutConsumersDeliversNothing() throws Exception {
    MQClient client = connectAndAddClient("CL1");
    Queue queue = broker.createQueue("Work", QueueType.PRODCONS);

    queue.send(serialize(client, "nobody works"));

    assertInboxEmpty(client);
    assertEquals(Map.of("CL1", 0), pendingMessageCountsByClientName());
  }
}
