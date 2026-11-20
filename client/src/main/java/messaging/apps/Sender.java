package messaging.apps;

import java.io.IOException;
import java.rmi.NotBoundException;
import java.rmi.RemoteException;
import java.util.List;
import messaging.client.MQClient;
import messaging.protocol.MessageQueue;
import messaging.protocol.MessageServer;
import messaging.protocol.QueueType;

/**
 * Example program that sends messages of several kinds. Run it while {@link Receiver} is waiting,
 * from another terminal or machine, and the receiver prints everything sent here.
 *
 * <p>Usage: {@code Sender <clientName> <registryHost> <registryPort>}
 */
final class Sender {

  /** Queue names shared with {@link Receiver}; both programs must use the same ones. */
  static final String WORDS_QUEUE = "Words";

  static final String POINTS_QUEUE = "Points";

  private final MQClient client;
  private final MessageServer broker;

  private Sender(MQClient client, MessageServer broker) {
    this.client = client;
    this.broker = broker;
  }

  public static void main(String[] args) {
    if (args.length != 3) {
      System.err.println("Usage: Sender <clientName> <registryHost> <registryPort>");
      System.exit(1);
    }
    try {
      MQClient client = new MQClient(args[0]);
      MessageServer broker = client.MQconnect(args[1], args[2]);
      new Sender(client, broker).sendExampleMessages();
      System.out.println("All example messages sent");
    } catch (NotBoundException e) {
      exitWithError("no broker is registered in the RMI registry", e);
    } catch (RemoteException e) {
      exitWithError("communication with the broker failed", e);
    } catch (IOException e) {
      exitWithError("could not serialize a message", e);
    }
    // The exported MQClient keeps RMI's threads running, so the JVM would not exit on its own.
    System.exit(0);
  }

  /**
   * Sends one message of each kind: a broadcast, standard library objects to a publish/subscribe
   * queue, and user-defined objects to a producer/consumer queue.
   */
  private void sendExampleMessages() throws IOException {
    broker.broadcast(client.serializeMessage("hello everyone"));

    MessageQueue words = broker.openQueue(WORDS_QUEUE, QueueType.PUBLISH_SUBSCRIBE);
    words.send(client.serializeMessage("hello"));
    words.send(client.serializeMessage(List.of("see", "you")));

    MessageQueue points = broker.openQueue(POINTS_QUEUE, QueueType.PRODUCER_CONSUMER);
    points.send(client.serializeMessage(new Point(111, 222)));
    // The second point gets random coordinates, from the constructor without arguments.
    points.send(client.serializeMessage(List.of(new Point(333, 444), new Point())));
  }

  private static void exitWithError(String problem, Exception cause) {
    System.err.println("Sender error: " + problem + ": " + cause);
    System.exit(1);
  }
}
