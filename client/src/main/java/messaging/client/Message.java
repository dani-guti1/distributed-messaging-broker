package messaging.client;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.ObjectInputStream;

/**
 * A received message: the queue it came from and its payload, still serialized.
 *
 * <p>The payload is deserialized only when the application asks for it with {@link #getMessage}.
 * That way the client library never needs the payload's class; only the application does.
 *
 * <p>Security note: deserializing bytes with Java serialization can run code from any class on the
 * classpath, so it is only safe when every sender is trusted. That holds in this system, where all
 * clients belong to the same deployment. Exposed to untrusted senders, {@link #getMessage} would
 * need an {@link java.io.ObjectInputFilter} that allows only the expected classes.
 */
public class Message {

  private final String queue;
  private final byte[] serializedPayload;

  /**
   * @param queue the queue the message was sent to, or {@code null} for a broadcast
   * @param serializedPayload the payload as the sender serialized it
   */
  public Message(String queue, byte[] serializedPayload) {
    this.queue = queue;
    this.serializedPayload = serializedPayload;
  }

  /** The queue the message was sent to, or {@code null} if it was a broadcast. */
  public String getQueue() {
    return queue;
  }

  /**
   * Deserializes and returns the payload. Each call returns a new copy of the object.
   *
   * @throws ClassNotFoundException if the payload's class is not on this application's classpath
   */
  public Object getMessage() throws ClassNotFoundException, IOException {
    try (ObjectInputStream objectStream =
        new ObjectInputStream(new ByteArrayInputStream(serializedPayload))) {
      return objectStream.readObject();
    }
  }
}
