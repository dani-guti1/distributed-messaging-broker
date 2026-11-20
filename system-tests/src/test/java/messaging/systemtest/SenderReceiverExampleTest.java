package messaging.systemtest;

import static messaging.systemtest.ConsoleText.SENDER_DONE;
import static messaging.systemtest.ConsoleText.receivedMessage;
import static messaging.systemtest.ConsoleText.receiverConnected;

import java.rmi.registry.LocateRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.regex.Pattern;
import messaging.protocol.ClientCallback;
import messaging.protocol.MessageQueue;
import messaging.protocol.MessageServer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The example programs of the spec: {@code Receiver} binds to two queues and waits ten seconds,
 * while {@code Sender}, in another process, broadcasts and sends messages of several types.
 */
class SenderReceiverExampleTest extends MessagingSystemTest {

  /** Receiver sleeps this long before polling, then prints what it got and exits. */
  private static final Duration RECEIVER_WAIT = Duration.ofSeconds(10);

  private static final List<String> RECEIVER_QUEUES = List.of("Words", "Points");

  /** Class of the two-element lists Sender builds with {@code List.of}. */
  private static final String TWO_ELEMENT_LIST_CLASS = "java.util.ImmutableCollections$List12";

  @Test
  @DisplayName("Receiver gets every message sent by Sender, from another process")
  void receiverPrintsEveryMessageTheSenderSent() throws Exception {
    ManagedProcess receiver = startClientProgram("Receiver", "receiver");
    awaitClientBoundToQueues("receiver", RECEIVER_QUEUES);

    ManagedProcess sender = startClientProgram("Sender", "sender");
    sender.awaitExit(ManagedProcess.OUTPUT_TIMEOUT);
    receiver.awaitExit(RECEIVER_WAIT.plus(ManagedProcess.OUTPUT_TIMEOUT));

    assertPrintedLine(sender.output(), SENDER_DONE);
    String output = receiver.output();
    assertPrintedLinesInOrder(
        output,
        receiverConnected(1),
        receivedMessage(null, "hello everyone", "java.lang.String"),
        receivedMessage("Words", "hello", "java.lang.String"),
        receivedMessage("Words", "[see, you]", TWO_ELEMENT_LIST_CLASS),
        receivedMessage("Points", "(111,222)", "messaging.apps.Point"));
    // The second point of the list is built with random coordinates.
    capturePrinted(
        output,
        "\tqueue \"Points\" message \"\\[\\(333,444\\), (\\(-?\\d+,-?\\d+\\))\\]\""
            + " class " + Pattern.quote(TWO_ELEMENT_LIST_CLASS));
  }

  /**
   * Waits until the client is bound to every given queue. Receiver prints nothing when it is ready,
   * and anything Sender sends before then would be lost, so the test asks the broker directly.
   */
  private void awaitClientBoundToQueues(String clientName, List<String> queueNames)
      throws Exception {
    MessageServer broker =
        (MessageServer) LocateRegistry.getRegistry(REGISTRY_HOST, registryPort)
            .lookup(MessageServer.REGISTRY_NAME);
    Instant deadline = Instant.now().plus(ManagedProcess.OUTPUT_TIMEOUT);
    while (Instant.now().isBefore(deadline)) {
      if (isBoundToAll(broker, clientName, queueNames)) {
        return;
      }
      Thread.sleep(50);
    }
    throw new AssertionError(clientName + " did not bind to " + queueNames + " in time");
  }

  private static boolean isBoundToAll(
      MessageServer broker, String clientName, List<String> queueNames)
      throws Exception {
    int boundQueues = 0;
    for (MessageQueue queue : broker.queueList()) {
      if (!queueNames.contains(queue.getName())) {
        continue;
      }
      for (ClientCallback client : queue.boundClients()) {
        if (client.getName().equals(clientName)) {
          boundQueues++;
        }
      }
    }
    return boundQueues == queueNames.size();
  }
}
