package messaging.systemtest;

import static messaging.systemtest.ConsoleText.ACKNOWLEDGED;
import static messaging.systemtest.ConsoleText.NO_MESSAGES;
import static messaging.systemtest.ConsoleText.POINT_CLASS;
import static messaging.systemtest.ConsoleText.REGISTERED;
import static messaging.systemtest.ConsoleText.UNREGISTERED;
import static messaging.systemtest.ConsoleText.boundTo;
import static messaging.systemtest.ConsoleText.broadcastObjectPattern;
import static messaging.systemtest.ConsoleText.broadcastString;
import static messaging.systemtest.ConsoleText.generatedString;
import static messaging.systemtest.ConsoleText.pendingMessages;
import static messaging.systemtest.ConsoleText.queueClients;
import static messaging.systemtest.ConsoleText.queueReady;
import static messaging.systemtest.ConsoleText.queueTypeConflict;
import static messaging.systemtest.ConsoleText.queues;
import static messaging.systemtest.ConsoleText.receivedMessage;
import static messaging.systemtest.ConsoleText.registeredClients;
import static messaging.systemtest.ConsoleText.sentObjectPattern;
import static messaging.systemtest.ConsoleText.sentString;
import static messaging.systemtest.ConsoleText.unboundFrom;
import static messaging.systemtest.ConsoleText.version;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The test sessions of the spec ({@code docs/mq-2025.html}), one per phase, replayed on a real
 * distributed deployment: registry, broker and each client console run in separate processes.
 *
 * <p>Each test types the same operations into the same consoles in the same order as the spec, and
 * checks that each console reports the same outcome the spec shows.
 */
class SpecificationScenariosTest extends MessagingSystemTest {

  private static final String STRING_CLASS = "java.lang.String";

  /** Queue name of a broadcast message, which belongs to no queue. */
  private static final String BROADCAST = null;

  @Test
  @DisplayName("Phase 1: a client contacts the broker")
  void clientGetsTheServiceVersionFromTheBroker() throws Exception {
    ConsoleSession client = startConsole("CL1");

    assertPrintedLine(client.execute("getProtocolVersion"), version(1));
  }

  @Test
  @DisplayName("Phase 2: the broker keeps the list of clients")
  void clientsJoinAndLeaveTheClientList() throws Exception {
    ConsoleSession first = startConsole("CL1");
    ConsoleSession second = startConsole("CL2");

    assertPrintedLine(first.execute("addClient"), REGISTERED);
    assertPrintedLine(second.execute("addClient"), REGISTERED);
    assertPrintedLine(first.execute("registeredClients"), registeredClients("CL1", "CL2"));

    assertPrintedLine(second.execute("removeClient"), UNREGISTERED);
    assertPrintedLine(first.execute("registeredClients"), registeredClients("CL1"));

    assertPrintedLine(first.execute("removeClient"), UNREGISTERED);
    assertPrintedLine(first.execute("registeredClients"), registeredClients());
  }

  @Test
  @DisplayName("Phase 3: broadcast reaches every client, the sender included")
  void broadcastReachesEveryRegisteredClient() throws Exception {
    ConsoleSession sender = startConsole("CL1");
    ConsoleSession other = startConsole("CL2");
    sender.execute("addClient");
    other.execute("addClient");

    String text = generatedString('A');
    assertPrintedLine(sender.execute("broadcastString"), broadcastString(text));
    String point =
        capturePrinted(
            sender.execute("broadcastClass", POINT_CLASS), broadcastObjectPattern(POINT_CLASS));

    for (ConsoleSession receiver : new ConsoleSession[] {sender, other}) {
      assertPrintedLine(receiver.execute("poll"), receivedMessage(BROADCAST, text, STRING_CLASS));
      assertPrintedLine(receiver.execute("poll"), receivedMessage(BROADCAST, point, POINT_CLASS));
      assertPrintedLine(receiver.execute("poll"), NO_MESSAGES);
    }
  }

  @Test
  @DisplayName("Phase 4: queues of both types are created")
  void queuesOfBothTypesAreCreated() throws Exception {
    ConsoleSession client = startConsole("CL1");

    assertPrintedLine(
        client.execute("openQueue", "MyQueue PUBLISH_SUBSCRIBE"),
        queueReady("MyQueue", "PUBLISH_SUBSCRIBE"));
    assertPrintedLine(
        client.execute("openQueue", "AnotherQueue PRODUCER_CONSUMER"),
        queueReady("AnotherQueue", "PRODUCER_CONSUMER"));
  }

  @Test
  @DisplayName("Phase 5: openQueue opens an existing queue and rejects a type mismatch")
  void existingQueueIsOpenedOrRejected() throws Exception {
    ConsoleSession client = startConsole("CL1");

    assertPrintedLine(
        client.execute("openQueue", "Q1 PUBLISH_SUBSCRIBE"),
        queueReady("Q1", "PUBLISH_SUBSCRIBE"));
    assertPrintedLine(
        client.execute("openQueue", "Q1 PUBLISH_SUBSCRIBE"),
        queueReady("Q1", "PUBLISH_SUBSCRIBE"));
    assertPrintedLine(
        client.execute("openQueue", "Q1 PRODUCER_CONSUMER"), queueTypeConflict("Q1"));
    assertPrintedLine(
        client.execute("openQueue", "Q2 PRODUCER_CONSUMER"),
        queueReady("Q2", "PRODUCER_CONSUMER"));

    assertPrintedLine(
        client.execute("queueList"), queues("Q1 (PUBLISH_SUBSCRIBE)", "Q2 (PRODUCER_CONSUMER)"));
  }

  @Test
  @DisplayName("Phase 6: clients bind to and unbind from a queue")
  void clientsBindAndUnbind() throws Exception {
    ConsoleSession first = startConsole("CL1");
    ConsoleSession second = startConsole("CL2");

    first.execute("openQueue", "Q PUBLISH_SUBSCRIBE");
    assertPrintedLine(first.execute("bind", "Q"), boundTo("Q"));
    second.execute("openQueue", "Q PUBLISH_SUBSCRIBE");
    assertPrintedLine(second.execute("boundClients", "Q"), queueClients("Q", "CL1"));

    assertPrintedLine(second.execute("bind", "Q"), boundTo("Q"));
    assertPrintedLine(second.execute("boundClients", "Q"), queueClients("Q", "CL1", "CL2"));

    assertPrintedLine(second.execute("unbind", "Q"), unboundFrom("Q"));
    assertPrintedLine(second.execute("boundClients", "Q"), queueClients("Q", "CL1"));
  }

  @Test
  @DisplayName("Phase 7: a publish/subscribe queue delivers to every subscriber")
  void publishSubscribeQueueDeliversToEverySubscriber() throws Exception {
    ConsoleSession first = startConsole("CL1");
    ConsoleSession second = startConsole("CL2");
    for (ConsoleSession client : new ConsoleSession[] {first, second}) {
      client.execute("addClient");
      client.execute("openQueue", "Q PUBLISH_SUBSCRIBE");
      client.execute("bind", "Q");
    }

    String text = generatedString('A');
    assertPrintedLine(second.execute("sendString", "Q"), sentString(text, "Q"));
    String point =
        capturePrinted(
            second.execute("sendClass", "Q " + POINT_CLASS), sentObjectPattern(POINT_CLASS, "Q"));

    for (ConsoleSession subscriber : new ConsoleSession[] {first, second}) {
      assertPrintedLine(subscriber.execute("poll"), receivedMessage("Q", text, STRING_CLASS));
      assertPrintedLine(subscriber.execute("poll"), receivedMessage("Q", point, POINT_CLASS));
      assertPrintedLine(subscriber.execute("poll"), NO_MESSAGES);
    }
  }

  @Test
  @DisplayName("Phase 8: the broker counts each client's unacknowledged messages")
  void brokerCountsPendingMessagesUntilAcknowledged() throws Exception {
    ConsoleSession subscriber = startConsole("CL1");
    ConsoleSession publisher = startConsole("CL2");
    subscriber.execute("addClient");
    subscriber.execute("openQueue", "Q PUBLISH_SUBSCRIBE");
    subscriber.execute("bind", "Q");
    publisher.execute("openQueue", "Q PUBLISH_SUBSCRIBE");

    publisher.execute("broadcastString");
    publisher.execute("sendString", "Q");
    assertPrintedLine(subscriber.execute("pendingMessageCounts"), pendingMessages("CL1=2"));

    assertPrintedLine(
        subscriber.execute("poll"),
        receivedMessage(BROADCAST, generatedString('A'), STRING_CLASS));
    assertPrintedLine(subscriber.execute("acknowledge"), ACKNOWLEDGED);
    assertPrintedLine(subscriber.execute("pendingMessageCounts"), pendingMessages("CL1=1"));
  }

  @Test
  @DisplayName("Phase 9: a producer/consumer queue delivers to the least loaded client")
  void producerConsumerQueueDeliversToTheLeastLoadedClient() throws Exception {
    ConsoleSession first = startConsole("CL1");
    ConsoleSession second = startConsole("CL2");
    ConsoleSession producer = startConsole("CL3");
    for (ConsoleSession consumer : new ConsoleSession[] {first, second}) {
      consumer.execute("addClient");
      consumer.execute("openQueue", "Q1 PUBLISH_SUBSCRIBE");
      consumer.execute("bind", "Q1");
      consumer.execute("openQueue", "Q2 PRODUCER_CONSUMER");
      consumer.execute("bind", "Q2");
    }

    // The producer is not registered, so its own broadcast does not reach it.
    producer.execute("broadcastString");
    producer.execute("openQueue", "Q1 PUBLISH_SUBSCRIBE");
    producer.execute("openQueue", "Q2 PRODUCER_CONSUMER");
    producer.execute("sendString", "Q1");

    String broadcastText = generatedString('A');
    String publishedText = generatedString('B');
    String workText = generatedString('C');

    // CL2 finishes one message, so it ends up less loaded than CL1.
    assertPrintedLine(
        second.execute("poll"), receivedMessage(BROADCAST, broadcastText, STRING_CLASS));
    assertPrintedLine(second.execute("acknowledge"), ACKNOWLEDGED);
    assertPrintedLine(producer.execute("pendingMessageCounts"), pendingMessages("CL1=2", "CL2=1"));

    assertPrintedLine(producer.execute("sendString", "Q2"), sentString(workText, "Q2"));

    assertPrintedLine(
        first.execute("poll"), receivedMessage(BROADCAST, broadcastText, STRING_CLASS));
    assertPrintedLine(first.execute("poll"), receivedMessage("Q1", publishedText, STRING_CLASS));
    assertPrintedLine(first.execute("poll"), NO_MESSAGES);

    assertPrintedLine(second.execute("poll"), receivedMessage("Q1", publishedText, STRING_CLASS));
    assertPrintedLine(second.execute("poll"), receivedMessage("Q2", workText, STRING_CLASS));
    assertPrintedLine(second.execute("poll"), NO_MESSAGES);
  }
}
