package messaging.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import messaging.protocol.Queue;
import messaging.protocol.QueueType;
import org.junit.jupiter.api.Test;

/** Phase 6 of the spec: clients bind to and unbind from a queue. */
class QueueBindingTest extends BrokerTestFixture {

  @Test
  void boundClientsAppearInTheQueueClientList() throws Exception {
    MQClient first = connectClient("CL1");
    MQClient second = connectClient("CL2");
    Queue queue = broker.createQueue("Q", QueueType.PUBSUB);

    queue.bind(first);
    assertEquals(List.of("CL1"), namesOf(queue.clientList()));

    queue.bind(second);
    assertEquals(List.of("CL1", "CL2"), namesOf(queue.clientList()));
  }

  @Test
  void unboundClientDisappearsFromTheQueueClientList() throws Exception {
    MQClient first = connectClient("CL1");
    MQClient second = connectClient("CL2");
    Queue queue = broker.createQueue("Q", QueueType.PUBSUB);
    queue.bind(first);
    queue.bind(second);

    queue.unbind(second);

    assertEquals(List.of("CL1"), namesOf(queue.clientList()));
  }

  @Test
  void bindingTheSameClientTwiceBindsItOnce() throws Exception {
    MQClient client = connectClient("CL1");
    Queue queue = broker.createQueue("Q", QueueType.PRODCONS);

    queue.bind(client);
    queue.bind(client);

    assertEquals(List.of("CL1"), namesOf(queue.clientList()));
  }

  @Test
  void bindingsAreSharedByEveryReferenceToTheSameQueue() throws Exception {
    MQClient first = connectClient("CL1");
    MQClient second = connectClient("CL2");
    Queue openedByFirst = broker.createQueue("Q", QueueType.PUBSUB);
    Queue openedBySecond = broker.createQueue("Q", QueueType.PUBSUB);

    openedByFirst.bind(first);
    openedBySecond.bind(second);

    assertEquals(List.of("CL1", "CL2"), namesOf(openedByFirst.clientList()));
  }

  @Test
  void bindingsAreIndependentPerQueue() throws Exception {
    MQClient client = connectClient("CL1");
    Queue bound = broker.createQueue("Bound", QueueType.PUBSUB);
    Queue other = broker.createQueue("Other", QueueType.PUBSUB);

    bound.bind(client);

    assertEquals(List.of("CL1"), namesOf(bound.clientList()));
    assertTrue(other.clientList().isEmpty());
  }
}
