package messaging.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.List;
import messaging.apps.Point;
import org.junit.jupiter.api.Test;

/**
 * Phase 3 of the spec: a broadcast reaches every registered client, including the sender, and is
 * marked with a {@code null} queue name.
 */
class BroadcastTest extends BrokerTestFixture {

  /** Broadcasts carry no queue name: the spec delivers them with {@code queue == null}. */
  private static final String NO_QUEUE = null;

  @Test
  void broadcastReachesEveryRegisteredClientIncludingTheSender() throws Exception {
    MQClient sender = connectAndAddClient("CL1");
    MQClient other = connectAndAddClient("CL2");

    broker.broadcast(serialize(sender, "hello everyone"));

    assertNextMessage(sender, NO_QUEUE, "hello everyone");
    assertNextMessage(other, NO_QUEUE, "hello everyone");
    assertInboxEmpty(sender);
    assertInboxEmpty(other);
  }

  @Test
  void messagesArePolledInArrivalOrder() throws Exception {
    MQClient client = connectAndAddClient("CL1");

    broker.broadcast(serialize(client, "first"));
    broker.broadcast(serialize(client, "second"));
    broker.broadcast(serialize(client, "third"));

    assertNextMessage(client, NO_QUEUE, "first");
    assertNextMessage(client, NO_QUEUE, "second");
    assertNextMessage(client, NO_QUEUE, "third");
    assertInboxEmpty(client);
  }

  @Test
  void userDefinedObjectsSurviveTheTrip() throws Exception {
    MQClient client = connectAndAddClient("CL1");

    broker.broadcast(serialize(client, new Point(111, 222)));

    Message message = client.poll();
    Point received = assertInstanceOf(Point.class, message.getMessage());
    assertEquals(111, received.getX());
    assertEquals(222, received.getY());
  }

  @Test
  void collectionsOfObjectsSurviveTheTrip() throws Exception {
    MQClient client = connectAndAddClient("CL1");

    broker.broadcast(serialize(client, List.of("see", "you")));

    assertNextMessage(client, NO_QUEUE, List.of("see", "you"));
  }

  @Test
  void clientsThatAreNotRegisteredDoNotReceiveBroadcasts() throws Exception {
    MQClient registered = connectAndAddClient("CL1");
    MQClient unregistered = connectClient("CL2");

    broker.broadcast(serialize(unregistered, "hello"));

    assertNextMessage(registered, NO_QUEUE, "hello");
    assertInboxEmpty(unregistered);
  }

  @Test
  void removedClientsStopReceivingBroadcasts() throws Exception {
    MQClient staying = connectAndAddClient("CL1");
    MQClient leaving = connectAndAddClient("CL2");

    broker.removeClient(leaving);
    broker.broadcast(serialize(staying, "hello"));

    assertNextMessage(staying, NO_QUEUE, "hello");
    assertInboxEmpty(leaving);
  }

  @Test
  void pollingAnEmptyInboxReturnsNull() throws Exception {
    MQClient client = connectAndAddClient("CL1");

    assertInboxEmpty(client);
  }
}
