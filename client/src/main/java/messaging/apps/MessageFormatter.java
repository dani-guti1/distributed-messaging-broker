package messaging.apps;

import java.io.IOException;
import messaging.client.Message;

/** Formats received messages the same way in every program, so their output reads alike. */
final class MessageFormatter {

  private MessageFormatter() {}

  /**
   * Describes a message in one line: where it came from, its payload and the payload's class. For
   * example: {@code queue "Words" message "hello" class java.lang.String}.
   *
   * @throws ClassNotFoundException if the payload's class is not on this program's classpath
   */
  static String describe(Message message) throws IOException, ClassNotFoundException {
    String source = message.getQueueName() == null ? "(broadcast)" : message.getQueueName();
    Object payload = message.getPayload();
    return "\tqueue \"" + source + "\" message \"" + payload + "\" class "
        + payload.getClass().getName();
  }
}
