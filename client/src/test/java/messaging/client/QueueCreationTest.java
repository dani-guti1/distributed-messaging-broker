package messaging.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import messaging.protocol.MessageQueue;
import messaging.protocol.QueueType;
import org.junit.jupiter.api.Test;

/**
 * Phases 4 and 5 of the spec: openQueue creates a queue, or opens it when one with the same name
 * and type already exists, and fails with {@code null} when the type differs.
 */
class QueueCreationTest extends BrokerTestFixture {

  @Test
  void createdQueueReportsItsNameAndType() throws Exception {
    MessageQueue publishSubscribe = broker.openQueue("MyQueue", QueueType.PUBLISH_SUBSCRIBE);
    MessageQueue producerConsumer = broker.openQueue("AnotherQueue", QueueType.PRODUCER_CONSUMER);

    assertEquals("MyQueue", publishSubscribe.getName());
    assertEquals(QueueType.PUBLISH_SUBSCRIBE, publishSubscribe.getQueueType());
    assertEquals("AnotherQueue", producerConsumer.getName());
    assertEquals(QueueType.PRODUCER_CONSUMER, producerConsumer.getQueueType());
  }

  @Test
  void creatingAnExistingQueueWithTheSameTypeOpensTheSameQueue() throws Exception {
    MessageQueue created = broker.openQueue("Q1", QueueType.PUBLISH_SUBSCRIBE);
    MessageQueue opened = broker.openQueue("Q1", QueueType.PUBLISH_SUBSCRIBE);

    // Remote stubs are equal when they point to the same remote object.
    assertEquals(created, opened);
    assertEquals(1, broker.queueList().size());
  }

  @Test
  void creatingAnExistingQueueWithAnotherTypeFailsWithNull() throws Exception {
    broker.openQueue("Q1", QueueType.PUBLISH_SUBSCRIBE);

    assertNull(broker.openQueue("Q1", QueueType.PRODUCER_CONSUMER));
    assertEquals(
        QueueType.PUBLISH_SUBSCRIBE,
        broker.openQueue("Q1", QueueType.PUBLISH_SUBSCRIBE).getQueueType());
  }

  @Test
  void queueListContainsEveryCreatedQueue() throws Exception {
    broker.openQueue("Q1", QueueType.PUBLISH_SUBSCRIBE);
    broker.openQueue("Q1", QueueType.PUBLISH_SUBSCRIBE);
    broker.openQueue("Q1", QueueType.PRODUCER_CONSUMER);
    broker.openQueue("Q2", QueueType.PRODUCER_CONSUMER);

    List<String> descriptions = new ArrayList<>();
    for (MessageQueue queue : broker.queueList()) {
      descriptions.add(queue.getName() + " " + queue.getQueueType());
    }

    assertEquals(2, descriptions.size());
    assertTrue(descriptions.containsAll(List.of("Q1 PUBLISH_SUBSCRIBE", "Q2 PRODUCER_CONSUMER")));
  }

  @Test
  void noQueuesExistInitially() throws Exception {
    assertTrue(broker.queueList().isEmpty());
  }
}
