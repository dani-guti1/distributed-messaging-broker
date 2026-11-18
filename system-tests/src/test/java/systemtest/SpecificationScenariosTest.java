package systemtest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static systemtest.ConsoleText.ACKNOWLEDGED;
import static systemtest.ConsoleText.ANY_RECEIVED_MESSAGE;
import static systemtest.ConsoleText.BOUND;
import static systemtest.ConsoleText.CLIENT_ADDED;
import static systemtest.ConsoleText.CLIENT_LIST_HEADER;
import static systemtest.ConsoleText.CLIENT_REMOVED;
import static systemtest.ConsoleText.POINT_CLASS;
import static systemtest.ConsoleText.QUEUE_CREATION_FAILED;
import static systemtest.ConsoleText.QUEUE_LIST_HEADER;
import static systemtest.ConsoleText.UNBOUND;
import static systemtest.ConsoleText.broadcastObjectSentPattern;
import static systemtest.ConsoleText.broadcastStringSent;
import static systemtest.ConsoleText.clientLine;
import static systemtest.ConsoleText.generatedString;
import static systemtest.ConsoleText.pendingCount;
import static systemtest.ConsoleText.queueClientListHeader;
import static systemtest.ConsoleText.queueCreated;
import static systemtest.ConsoleText.queueEntry;
import static systemtest.ConsoleText.receivedMessage;
import static systemtest.ConsoleText.sendObjectSentPattern;
import static systemtest.ConsoleText.sendStringSent;
import static systemtest.ConsoleText.version;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The test sessions of the spec ({@code docs/mq-2025.html}), one per phase, replayed on a real
 * distributed deployment: registry, broker and each client console run in separate processes.
 *
 * <p>Each test types the same commands into the same consoles in the same order as the spec, and
 * checks the lines the spec shows each console printing.
 */
class SpecificationScenariosTest extends MessagingSystemTest {

  private static final String STRING_CLASS = "java.lang.String";
  private static final String BROADCAST = "null";

  @Test
  @DisplayName("Phase 1: a client contacts the broker")
  void clientGetsTheServiceVersionFromTheBroker() throws Exception {
    TestConsole client = startConsole("CL1");

    assertPrintedLine(client.execute("getVersion"), version(1));
  }

  @Test
  @DisplayName("Phase 2: the broker keeps the list of clients")
  void clientsJoinAndLeaveTheClientList() throws Exception {
    TestConsole first = startConsole("CL1");
    TestConsole second = startConsole("CL2");

    assertPrintedLine(first.execute("addClient"), CLIENT_ADDED);
    assertPrintedLine(second.execute("addClient"), CLIENT_ADDED);
    assertPrintedLinesInOrder(
        first.execute("clientList"), CLIENT_LIST_HEADER, clientLine("CL1", "CL2"));

    assertPrintedLine(second.execute("removeClient"), CLIENT_REMOVED);
    assertPrintedLinesInOrder(first.execute("clientList"), CLIENT_LIST_HEADER, clientLine("CL1"));

    assertPrintedLine(first.execute("removeClient"), CLIENT_REMOVED);
    assertNotPrinted(first.execute("clientList"), "Client CL");
  }

  @Test
  @DisplayName("Phase 3: broadcast reaches every client, the sender included")
  void broadcastReachesEveryRegisteredClient() throws Exception {
    TestConsole sender = startConsole("CL1");
    TestConsole other = startConsole("CL2");
    sender.execute("addClient");
    other.execute("addClient");

    String text = generatedString('A');
    assertPrintedLine(sender.execute("broadcastString"), broadcastStringSent(text));
    String point =
        capturePrinted(
            sender.execute("broadcastClass", POINT_CLASS),
            broadcastObjectSentPattern(POINT_CLASS));

    for (TestConsole receiver : new TestConsole[] {sender, other}) {
      assertPrintedLine(receiver.execute("poll"), receivedMessage(BROADCAST, text, STRING_CLASS));
      assertPrintedLine(receiver.execute("poll"), receivedMessage(BROADCAST, point, POINT_CLASS));
      assertNotPrinted(receiver.execute("poll"), ANY_RECEIVED_MESSAGE);
    }
  }

  @Test
  @DisplayName("Phase 4: queues of both types are created")
  void queuesOfBothTypesAreCreated() throws Exception {
    TestConsole client = startConsole("CL1");

    assertPrintedLine(
        client.execute("createQueue", "MyQueue PUBSUB"), queueCreated("MyQueue", "PUBSUB"));
    assertPrintedLine(
        client.execute("createQueue", "AnotherQueue PRODCONS"),
        queueCreated("AnotherQueue", "PRODCONS"));
  }

  @Test
  @DisplayName("Phase 5: createQueue opens an existing queue and rejects a type mismatch")
  void existingQueueIsOpenedOrRejected() throws Exception {
    TestConsole client = startConsole("CL1");

    assertPrintedLine(client.execute("createQueue", "Q1 PUBSUB"), queueCreated("Q1", "PUBSUB"));
    assertPrintedLine(client.execute("createQueue", "Q1 PUBSUB"), queueCreated("Q1", "PUBSUB"));
    assertPrintedLine(client.execute("createQueue", "Q1 PRODCONS"), QUEUE_CREATION_FAILED);
    assertPrintedLine(client.execute("createQueue", "Q2 PRODCONS"), queueCreated("Q2", "PRODCONS"));

    String queueList = client.execute("queueList");
    assertPrintedLine(queueList, QUEUE_LIST_HEADER);
    // The broker keeps queues in a hash map, so the listing order is not defined.
    String listedQueues = queueList.lines().filter(line -> line.contains("Queue Q")).findFirst()
        .orElse("");
    assertEquals(
        2, listedQueues.split("  Queue ").length - 1, "expected two queues in: " + queueList);
    assertTrue(listedQueues.contains(queueEntry("Q1", "PUBSUB")));
    assertTrue(listedQueues.contains(queueEntry("Q2", "PRODCONS")));
  }

  @Test
  @DisplayName("Phase 6: clients bind to and unbind from a queue")
  void clientsBindAndUnbind() throws Exception {
    TestConsole first = startConsole("CL1");
    TestConsole second = startConsole("CL2");

    first.execute("createQueue", "Q PUBSUB");
    assertPrintedLine(first.execute("bind", "Q"), BOUND);
    second.execute("createQueue", "Q PUBSUB");
    assertPrintedLinesInOrder(
        second.execute("queueClientList", "Q"), queueClientListHeader("Q"), clientLine("CL1"));

    assertPrintedLine(second.execute("bind", "Q"), BOUND);
    assertPrintedLinesInOrder(
        second.execute("queueClientList", "Q"),
        queueClientListHeader("Q"),
        clientLine("CL1", "CL2"));

    assertPrintedLine(second.execute("unbind", "Q"), UNBOUND);
    assertPrintedLinesInOrder(
        second.execute("queueClientList", "Q"), queueClientListHeader("Q"), clientLine("CL1"));
  }

  @Test
  @DisplayName("Phase 7: a publish/subscribe queue delivers to every subscriber")
  void publishSubscribeQueueDeliversToEverySubscriber() throws Exception {
    TestConsole first = startConsole("CL1");
    TestConsole second = startConsole("CL2");
    for (TestConsole client : new TestConsole[] {first, second}) {
      client.execute("addClient");
      client.execute("createQueue", "Q PUBSUB");
      client.execute("bind", "Q");
    }

    String text = generatedString('A');
    assertPrintedLine(second.execute("sendString", "Q"), sendStringSent(text));
    String point =
        capturePrinted(
            second.execute("sendClass", "Q " + POINT_CLASS), sendObjectSentPattern(POINT_CLASS));

    for (TestConsole subscriber : new TestConsole[] {first, second}) {
      assertPrintedLine(subscriber.execute("poll"), receivedMessage("Q", text, STRING_CLASS));
      assertPrintedLine(subscriber.execute("poll"), receivedMessage("Q", point, POINT_CLASS));
      assertNotPrinted(subscriber.execute("poll"), ANY_RECEIVED_MESSAGE);
    }
  }

  @Test
  @DisplayName("Phase 8: the broker counts each client's unacknowledged messages")
  void brokerCountsPendingMessagesUntilAcknowledged() throws Exception {
    TestConsole subscriber = startConsole("CL1");
    TestConsole publisher = startConsole("CL2");
    subscriber.execute("addClient");
    subscriber.execute("createQueue", "Q PUBSUB");
    subscriber.execute("bind", "Q");
    publisher.execute("createQueue", "Q PUBSUB");

    publisher.execute("broadcastString");
    publisher.execute("sendString", "Q");
    assertPrintedLine(subscriber.execute("clientsQueueLength"), pendingCount("CL1", 2));

    assertPrintedLine(
        subscriber.execute("poll"),
        receivedMessage(BROADCAST, generatedString('A'), STRING_CLASS));
    assertPrintedLine(subscriber.execute("ack"), ACKNOWLEDGED);
    assertPrintedLine(subscriber.execute("clientsQueueLength"), pendingCount("CL1", 1));
  }

  @Test
  @DisplayName("Phase 9: a producer/consumer queue delivers to the least loaded client")
  void producerConsumerQueueDeliversToTheLeastLoadedClient() throws Exception {
    TestConsole first = startConsole("CL1");
    TestConsole second = startConsole("CL2");
    TestConsole producer = startConsole("CL3");
    for (TestConsole consumer : new TestConsole[] {first, second}) {
      consumer.execute("addClient");
      consumer.execute("createQueue", "Q1 PUBSUB");
      consumer.execute("bind", "Q1");
      consumer.execute("createQueue", "Q2 PRODCONS");
      consumer.execute("bind", "Q2");
    }

    // The producer is not registered, so its own broadcast does not reach it.
    producer.execute("broadcastString");
    producer.execute("createQueue", "Q1 PUBSUB");
    producer.execute("createQueue", "Q2 PRODCONS");
    producer.execute("sendString", "Q1");

    String broadcastText = generatedString('A');
    String publishedText = generatedString('B');
    String workText = generatedString('C');

    // CL2 finishes one message, so it ends up less loaded than CL1.
    assertPrintedLine(
        second.execute("poll"), receivedMessage(BROADCAST, broadcastText, STRING_CLASS));
    assertPrintedLine(second.execute("ack"), ACKNOWLEDGED);
    String pendingCounts = producer.execute("clientsQueueLength");
    assertPrintedLine(pendingCounts, pendingCount("CL1", 2));
    assertPrintedLine(pendingCounts, pendingCount("CL2", 1));

    assertPrintedLine(producer.execute("sendString", "Q2"), sendStringSent(workText));

    assertPrintedLine(
        first.execute("poll"), receivedMessage(BROADCAST, broadcastText, STRING_CLASS));
    assertPrintedLine(first.execute("poll"), receivedMessage("Q1", publishedText, STRING_CLASS));
    assertNotPrinted(first.execute("poll"), ANY_RECEIVED_MESSAGE);

    assertPrintedLine(second.execute("poll"), receivedMessage("Q1", publishedText, STRING_CLASS));
    assertPrintedLine(second.execute("poll"), receivedMessage("Q2", workText, STRING_CLASS));
    assertNotPrinted(second.execute("poll"), ANY_RECEIVED_MESSAGE);
  }
}
