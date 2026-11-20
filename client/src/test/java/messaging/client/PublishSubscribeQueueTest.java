package messaging.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import messaging.apps.Point;
import messaging.protocol.MessageQueue;
import messaging.protocol.QueueType;
import org.junit.jupiter.api.Test;

/** Phase 7 of the spec: a publish/subscribe queue delivers each message to every bound client. */
class PublishSubscribeQueueTest extends BrokerTestFixture {

  @Test
  void everyBoundClientReceivesEveryMessageInOrder() throws Exception {
    MQClient first = connectAndAddClient("CL1");
    MQClient second = connectAndAddClient("CL2");
    MessageQueue queue = broker.openQueue("Q", QueueType.PUBLISH_SUBSCRIBE);
    queue.bind(first);
    queue.bind(second);

    queue.send(serialize(second, "AAAA"));
    queue.send(serialize(second, new Point(1, 2)));

    for (MQClient subscriber : new MQClient[] {first, second}) {
      assertNextMessage(subscriber, "Q", "AAAA");
      Point point = assertInstanceOf(Point.class, subscriber.poll().getMessage());
      assertEquals(1, point.getX());
      assertEquals(2, point.getY());
      assertInboxEmpty(subscriber);
    }
  }

  @Test
  void clientsThatAreNotBoundReceiveNothing() throws Exception {
    MQClient subscriber = connectAndAddClient("CL1");
    MQClient publisher = connectAndAddClient("CL2");
    MessageQueue queue = broker.openQueue("Q", QueueType.PUBLISH_SUBSCRIBE);
    queue.bind(subscriber);

    queue.send(serialize(publisher, "hello"));

    assertNextMessage(subscriber, "Q", "hello");
    assertInboxEmpty(publisher);
  }

  @Test
  void unboundClientStopsReceivingMessages() throws Exception {
    MQClient staying = connectAndAddClient("CL1");
    MQClient leaving = connectAndAddClient("CL2");
    MessageQueue queue = broker.openQueue("Q", QueueType.PUBLISH_SUBSCRIBE);
    queue.bind(staying);
    queue.bind(leaving);

    queue.unbind(leaving);
    queue.send(serialize(staying, "hello"));

    assertNextMessage(staying, "Q", "hello");
    assertInboxEmpty(leaving);
  }

  @Test
  void messagesAreTaggedWithTheQueueTheyCameFrom() throws Exception {
    MQClient client = connectAndAddClient("CL1");
    MessageQueue points = broker.openQueue("Points", QueueType.PUBLISH_SUBSCRIBE);
    MessageQueue words = broker.openQueue("Words", QueueType.PUBLISH_SUBSCRIBE);
    points.bind(client);
    words.bind(client);

    words.send(serialize(client, "hello"));
    broker.broadcast(serialize(client, "everyone"));
    points.send(serialize(client, "origin"));

    assertNextMessage(client, "Words", "hello");
    assertNextMessage(client, null, "everyone");
    assertNextMessage(client, "Points", "origin");
  }

  @Test
  void sendingToAQueueWithoutSubscribersDeliversNothing() throws Exception {
    MQClient client = connectAndAddClient("CL1");
    MessageQueue queue = broker.openQueue("Q", QueueType.PUBLISH_SUBSCRIBE);

    queue.send(serialize(client, "nobody listens"));

    assertInboxEmpty(client);
  }
}
