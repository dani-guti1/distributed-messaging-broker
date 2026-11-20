package messaging.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import messaging.protocol.MessageQueue;
import messaging.protocol.QueueType;
import org.junit.jupiter.api.Test;

/**
 * Phase 8 of the spec: the broker counts, per registered client, the messages delivered to it and
 * not yet acknowledged. Every delivery increments the count and every {@code acknowledge} decrements it.
 */
class PendingMessageCountTest extends BrokerTestFixture {

  @Test
  void newlyRegisteredClientHasNoPendingMessages() throws Exception {
    connectAndAddClient("CL1");

    assertEquals(Map.of("CL1", 0), pendingMessageCountsByClientName());
  }

  /** The exact scenario from the spec, phase 8. */
  @Test
  void broadcastsAndQueueMessagesCountUntilAcknowledged() throws Exception {
    MQClient subscriber = connectAndAddClient("CL1");
    MQClient publisher = connectClient("CL2");
    MessageQueue queue = broker.openQueue("Q", QueueType.PUBLISH_SUBSCRIBE);
    queue.bind(subscriber);

    broker.broadcast(serialize(publisher, "AAAA"));
    queue.send(serialize(publisher, "BBBB"));
    assertEquals(Map.of("CL1", 2), pendingMessageCountsByClientName());

    assertNextMessage(subscriber, null, "AAAA");
    broker.acknowledge(subscriber);
    assertEquals(Map.of("CL1", 1), pendingMessageCountsByClientName());
  }

  @Test
  void pollingAloneDoesNotChangeTheCount() throws Exception {
    MQClient client = connectAndAddClient("CL1");

    broker.broadcast(serialize(client, "hello"));
    client.poll();

    // Processing ends when the application says so with acknowledge, not when it takes the message.
    assertEquals(Map.of("CL1", 1), pendingMessageCountsByClientName());
  }

  @Test
  void broadcastIncrementsTheCountOfEveryRegisteredClient() throws Exception {
    MQClient first = connectAndAddClient("CL1");
    connectAndAddClient("CL2");

    broker.broadcast(serialize(first, "one"));
    broker.broadcast(serialize(first, "two"));

    assertEquals(Map.of("CL1", 2, "CL2", 2), pendingMessageCountsByClientName());
  }

  @Test
  void ackOnlyAffectsTheAcknowledgingClient() throws Exception {
    MQClient first = connectAndAddClient("CL1");
    connectAndAddClient("CL2");
    broker.broadcast(serialize(first, "hello"));

    broker.acknowledge(first);

    assertEquals(Map.of("CL1", 0, "CL2", 1), pendingMessageCountsByClientName());
  }

  @Test
  void removedClientIsNoLongerTracked() throws Exception {
    MQClient staying = connectAndAddClient("CL1");
    MQClient leaving = connectAndAddClient("CL2");

    broker.removeClient(leaving);
    broker.broadcast(serialize(staying, "hello"));

    assertEquals(Map.of("CL1", 1), pendingMessageCountsByClientName());
  }
}
