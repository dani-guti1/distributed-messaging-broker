package messaging.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import messaging.protocol.MessageQueue;
import messaging.protocol.QueueType;
import org.junit.jupiter.api.Test;

/** Phase 6 of the spec: clients bind to and unbind from a queue. */
class QueueBindingTest extends BrokerTestFixture {

  @Test
  void boundClientsAppearInTheQueueClientList() throws Exception {
    MQClient first = connectClient("CL1");
    MQClient second = connectClient("CL2");
    MessageQueue queue = broker.openQueue("Q", QueueType.PUBLISH_SUBSCRIBE);

    queue.bind(first);
    assertEquals(List.of("CL1"), namesOf(queue.boundClients()));

    queue.bind(second);
    assertEquals(List.of("CL1", "CL2"), namesOf(queue.boundClients()));
  }

  @Test
  void unboundClientDisappearsFromTheQueueClientList() throws Exception {
    MQClient first = connectClient("CL1");
    MQClient second = connectClient("CL2");
    MessageQueue queue = broker.openQueue("Q", QueueType.PUBLISH_SUBSCRIBE);
    queue.bind(first);
    queue.bind(second);

    queue.unbind(second);

    assertEquals(List.of("CL1"), namesOf(queue.boundClients()));
  }

  @Test
  void bindingTheSameClientTwiceBindsItOnce() throws Exception {
    MQClient client = connectClient("CL1");
    MessageQueue queue = broker.openQueue("Q", QueueType.PRODUCER_CONSUMER);

    queue.bind(client);
    queue.bind(client);

    assertEquals(List.of("CL1"), namesOf(queue.boundClients()));
  }

  @Test
  void bindingsAreSharedByEveryReferenceToTheSameQueue() throws Exception {
    MQClient first = connectClient("CL1");
    MQClient second = connectClient("CL2");
    MessageQueue openedByFirst = broker.openQueue("Q", QueueType.PUBLISH_SUBSCRIBE);
    MessageQueue openedBySecond = broker.openQueue("Q", QueueType.PUBLISH_SUBSCRIBE);

    openedByFirst.bind(first);
    openedBySecond.bind(second);

    assertEquals(List.of("CL1", "CL2"), namesOf(openedByFirst.boundClients()));
  }

  @Test
  void bindingsAreIndependentPerQueue() throws Exception {
    MQClient client = connectClient("CL1");
    MessageQueue bound = broker.openQueue("Bound", QueueType.PUBLISH_SUBSCRIBE);
    MessageQueue other = broker.openQueue("Other", QueueType.PUBLISH_SUBSCRIBE);

    bound.bind(client);

    assertEquals(List.of("CL1"), namesOf(bound.boundClients()));
    assertTrue(other.boundClients().isEmpty());
  }
}
