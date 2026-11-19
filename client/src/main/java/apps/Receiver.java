package apps;

import java.io.IOException;
import java.rmi.NotBoundException;
import java.rmi.RemoteException;
import java.time.Duration;
import mq.MQClient;
import mq.Message;
import mqprot.MQSrv;
import mqprot.Queue;
import mqprot.QueueType;

/**
 * Example program that receives what {@link Sender} sends. It subscribes to the example queues,
 * waits so that a sender can run meanwhile, then prints and acknowledges every received message.
 *
 * <p>Usage: {@code Receiver <clientName> <registryHost> <registryPort>}
 */
final class Receiver {

  /** How long to collect messages before reading them. Gives time to start the sender. */
  private static final Duration COLLECTION_TIME = Duration.ofSeconds(10);

  private final MQClient client;
  private final MQSrv broker;

  private Receiver(MQClient client, MQSrv broker) {
    this.client = client;
    this.broker = broker;
  }

  public static void main(String[] args) {
    if (args.length != 3) {
      System.err.println("Usage: Receiver <clientName> <registryHost> <registryPort>");
      System.exit(1);
    }
    try {
      MQClient client = new MQClient(args[0]);
      MQSrv broker = client.MQconnect(args[1], args[2]);
      new Receiver(client, broker).receiveExampleMessages();
    } catch (NotBoundException e) {
      exitWithError("no broker is registered in the RMI registry", e);
    } catch (RemoteException e) {
      exitWithError("communication with the broker failed", e);
    } catch (IOException | ClassNotFoundException e) {
      exitWithError("could not deserialize a message", e);
    } catch (InterruptedException e) {
      exitWithError("interrupted while waiting for messages", e);
    }
    // The exported MQClient keeps RMI's threads running, so the JVM would not exit on its own.
    System.exit(0);
  }

  private void receiveExampleMessages()
      throws IOException, ClassNotFoundException, InterruptedException {
    System.out.println("Connected to broker version " + broker.getVersion());

    Queue words = broker.createQueue(Sender.WORDS_QUEUE, QueueType.PUBSUB);
    Queue points = broker.createQueue(Sender.POINTS_QUEUE, QueueType.PRODCONS);
    broker.addClient(client);
    words.bind(client);
    points.bind(client);

    // Messages arrive in the background, pushed by the broker into the client's inbox.
    Thread.sleep(COLLECTION_TIME.toMillis());
    printAndAcknowledgeReceivedMessages();

    words.unbind(client);
    points.unbind(client);
    broker.removeClient(client);
  }

  private void printAndAcknowledgeReceivedMessages()
      throws IOException, ClassNotFoundException {
    Message message;
    while ((message = client.poll()) != null) {
      System.out.println(describe(message));
      broker.ack(client);
    }
  }

  /** Formats a message as one line: where it came from, its payload and the payload's class. */
  private static String describe(Message message) throws IOException, ClassNotFoundException {
    String source = message.getQueue() == null ? "(broadcast)" : message.getQueue();
    Object payload = message.getMessage();
    return "\tqueue \"" + source + "\" message \"" + payload + "\" class "
        + payload.getClass().getName();
  }

  private static void exitWithError(String problem, Exception cause) {
    System.err.println("Receiver error: " + problem + ": " + cause);
    System.exit(1);
  }
}
