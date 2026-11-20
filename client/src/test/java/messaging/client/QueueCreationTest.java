package messaging.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import messaging.protocol.Queue;
import messaging.protocol.QueueType;
import org.junit.jupiter.api.Test;

/**
 * Phases 4 and 5 of the spec: createQueue creates a queue, or opens it when one with the same name
 * and type already exists, and fails with {@code null} when the type differs.
 */
class QueueCreationTest extends BrokerTestFixture {

  @Test
  void createdQueueReportsItsNameAndType() throws Exception {
    Queue publishSubscribe = broker.createQueue("MyQueue", QueueType.PUBSUB);
    Queue producerConsumer = broker.createQueue("AnotherQueue", QueueType.PRODCONS);

    assertEquals("MyQueue", publishSubscribe.getName());
    assertEquals(QueueType.PUBSUB, publishSubscribe.getQueueType());
    assertEquals("AnotherQueue", producerConsumer.getName());
    assertEquals(QueueType.PRODCONS, producerConsumer.getQueueType());
  }

  @Test
  void creatingAnExistingQueueWithTheSameTypeOpensTheSameQueue() throws Exception {
    Queue created = broker.createQueue("Q1", QueueType.PUBSUB);
    Queue opened = broker.createQueue("Q1", QueueType.PUBSUB);

    // Remote stubs are equal when they point to the same remote object.
    assertEquals(created, opened);
    assertEquals(1, broker.queueList().size());
  }

  @Test
  void creatingAnExistingQueueWithAnotherTypeFailsWithNull() throws Exception {
    broker.createQueue("Q1", QueueType.PUBSUB);

    assertNull(broker.createQueue("Q1", QueueType.PRODCONS));
    assertEquals(QueueType.PUBSUB, broker.createQueue("Q1", QueueType.PUBSUB).getQueueType());
  }

  @Test
  void queueListContainsEveryCreatedQueue() throws Exception {
    broker.createQueue("Q1", QueueType.PUBSUB);
    broker.createQueue("Q1", QueueType.PUBSUB);
    broker.createQueue("Q1", QueueType.PRODCONS);
    broker.createQueue("Q2", QueueType.PRODCONS);

    List<String> descriptions = new ArrayList<>();
    for (Queue queue : broker.queueList()) {
      descriptions.add(queue.getName() + " " + queue.getQueueType());
    }

    assertEquals(2, descriptions.size());
    assertTrue(descriptions.containsAll(List.of("Q1 PUBSUB", "Q2 PRODCONS")));
  }

  @Test
  void noQueuesExistInitially() throws Exception {
    assertTrue(broker.queueList().isEmpty());
  }
}
