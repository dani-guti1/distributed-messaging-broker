package messaging.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.rmi.server.UnicastRemoteObject;
import java.util.List;
import messaging.apps.Point;
import org.junit.jupiter.api.Test;

/** Unit tests for the message container and serialization, with no broker involved. */
class MessageTest {

  @Test
  void serializedPayloadIsRestoredOnAccess() throws Exception {
    Client client = new Client("unit");
    try {
      Message message = new Message("Q", client.serializePayload(List.of("see", "you")));

      assertEquals("Q", message.getQueueName());
      assertEquals(List.of("see", "you"), message.getPayload());
    } finally {
      UnicastRemoteObject.unexportObject(client, true);
    }
  }

  @Test
  void userDefinedSerializableClassesRoundTrip() throws Exception {
    Client client = new Client("unit");
    try {
      Message message = new Message(null, client.serializePayload(new Point(333, 444)));

      assertNull(message.getQueueName());
      Point point = assertInstanceOf(Point.class, message.getPayload());
      assertEquals(333, point.getX());
      assertEquals(444, point.getY());
    } finally {
      UnicastRemoteObject.unexportObject(client, true);
    }
  }
}
