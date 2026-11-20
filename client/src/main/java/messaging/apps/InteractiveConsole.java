package messaging.apps;

import java.io.IOException;
import java.rmi.NotBoundException;
import java.rmi.RemoteException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Scanner;
import java.util.TreeMap;
import messaging.client.Client;
import messaging.client.Message;
import messaging.protocol.ClientCallback;
import messaging.protocol.MessageQueue;
import messaging.protocol.MessageServer;
import messaging.protocol.QueueType;

/**
 * Interactive console to try every operation of the messaging system by hand. Each console is one
 * client: start several, in different terminals or machines, and watch messages travel between
 * them.
 *
 * <p>Operations are typed one per line. Some ask for more input on the next line, such as a queue
 * name. Commands can also be piped in from a file, one per line.
 *
 * <p>Usage: {@code InteractiveConsole <clientName> <registryHost> <registryPort>}
 */
final class InteractiveConsole {

  private static final String PROMPT = "Enter an operation (Ctrl-D to quit)";

  private static final List<String> OPERATIONS =
      List.of(
          "getProtocolVersion", "addClient", "removeClient", "registeredClients",
          "broadcastString", "broadcastClass", "poll", "openQueue", "queueList", "bind", "unbind",
          "boundClients", "sendString", "sendClass", "acknowledge", "pendingMessageCounts");

  private static final int GENERATED_STRING_LENGTH = 32;

  private final Client client;
  private final MessageServer broker;

  /**
   * The only reader of standard input. A {@code Scanner} reads ahead, so a second one over the same
   * stream would lose whatever the first had already buffered.
   */
  private final Scanner input;

  /** Queues opened with openQueue. The other queue operations refer to them by name. */
  private final Map<String, MessageQueue> openedQueues = new HashMap<>();

  /** Letter for the next generated string, so every string sent is easy to tell apart. */
  private char nextLetter = 'A';

  private boolean isRegistered = false;

  private InteractiveConsole(Client client, MessageServer broker, Scanner input) {
    this.client = client;
    this.broker = broker;
    this.input = input;
  }

  // ---------------------------------------------------------------------------
  // Session
  // ---------------------------------------------------------------------------

  public static void main(String[] args) {
    if (args.length != 3) {
      System.err.println("Usage: InteractiveConsole <clientName> <registryHost> <registryPort>");
      System.exit(1);
    }
    try {
      Client client = new Client(args[0]);
      MessageServer broker = client.connect(args[1], args[2]);
      new InteractiveConsole(client, broker, new Scanner(System.in)).run();
    } catch (NotBoundException e) {
      exitWithError("no broker is registered in the RMI registry", e);
    } catch (RemoteException e) {
      exitWithError("communication with the broker failed", e);
    }
    // The exported Client keeps RMI's threads running, so the JVM would not exit on its own.
    System.exit(0);
  }

  /**
   * Reads and runs operations until the input ends. A failed operation is reported and the session
   * goes on; losing the connection to the broker ends it.
   */
  private void run() throws RemoteException {
    System.out.println("Operations: " + String.join(" | ", OPERATIONS));
    while (true) {
      System.out.println(PROMPT);
      if (!input.hasNextLine()) {
        return;
      }
      String operation = input.nextLine().trim();
      if (operation.isEmpty()) {
        continue;
      }
      try {
        execute(operation);
      } catch (OperationFailedException e) {
        System.err.println("Error: " + e.getMessage());
      }
    }
  }

  private void execute(String operation) throws RemoteException, OperationFailedException {
    switch (operation) {
      case "getProtocolVersion" -> printVersion();
      case "addClient" -> register();
      case "removeClient" -> unregister();
      case "registeredClients" -> printRegisteredClients();
      case "broadcastString" -> broadcastGeneratedString();
      case "broadcastClass" -> broadcastNewObject();
      case "poll" -> pollOneMessage();
      case "openQueue" -> openQueue();
      case "queueList" -> printQueues();
      case "bind" -> bindToQueue();
      case "unbind" -> unbindFromQueue();
      case "boundClients" -> printQueueClients();
      case "sendString" -> sendGeneratedString();
      case "sendClass" -> sendNewObject();
      case "acknowledge" -> acknowledgeOneMessage();
      case "pendingMessageCounts" -> printPendingMessages();
      default -> throw new OperationFailedException("Unknown operation \"" + operation + "\"");
    }
  }

  // ---------------------------------------------------------------------------
  // Registration
  // ---------------------------------------------------------------------------

  private void printVersion() throws RemoteException {
    System.out.println("Broker version: " + broker.getProtocolVersion());
  }

  private void register() throws RemoteException {
    if (isRegistered) {
      System.out.println("Already registered");
      return;
    }
    broker.addClient(client);
    isRegistered = true;
    System.out.println("Registered with the broker");
  }

  private void unregister() throws RemoteException {
    if (!isRegistered) {
      System.out.println("Not registered");
      return;
    }
    broker.removeClient(client);
    isRegistered = false;
    System.out.println("Unregistered from the broker");
  }

  private void printRegisteredClients() throws RemoteException {
    System.out.println("Registered clients: " + joinNames(broker.registeredClients()));
  }

  // ---------------------------------------------------------------------------
  // Broadcast and receiving
  // ---------------------------------------------------------------------------

  private void broadcastGeneratedString() throws RemoteException, OperationFailedException {
    String text = nextGeneratedString();
    broker.broadcast(serialize(text));
    System.out.println("Broadcast string \"" + text + "\"");
  }

  private void broadcastNewObject() throws RemoteException, OperationFailedException {
    String[] answer =
        askFor("Enter the fully qualified name (package.Class) of the class to send", 1);
    Object payload = instantiate(answer[0]);
    broker.broadcast(serialize(payload));
    System.out.println("Broadcast object " + payload + " of class " + answer[0]);
  }

  private void pollOneMessage() throws OperationFailedException {
    Message message = client.poll();
    if (message == null) {
      System.out.println("No messages");
      return;
    }
    try {
      System.out.println(MessageFormatter.describe(message));
    } catch (IOException | ClassNotFoundException e) {
      throw new OperationFailedException("Cannot read the received message: " + e);
    }
  }

  // ---------------------------------------------------------------------------
  // Queues
  // ---------------------------------------------------------------------------

  private void openQueue() throws RemoteException, OperationFailedException {
    String[] answer =
        askFor("Enter the queue name and its type (PUBLISH_SUBSCRIBE or PRODUCER_CONSUMER)", 2);
    String queueName = answer[0];
    QueueType type = parseQueueType(answer[1]);
    MessageQueue queue = broker.openQueue(queueName, type);
    if (queue == null) {
      throw new OperationFailedException(
          "Cannot open queue \"" + queueName + "\": it already exists with another type");
    }
    openedQueues.put(queueName, queue);
    System.out.println("Queue \"" + queueName + "\" of type " + type + " is ready");
  }

  /** Lists queues sorted by name, because the broker returns them in no particular order. */
  private void printQueues() throws RemoteException {
    Map<String, QueueType> typesByName = new TreeMap<>();
    for (MessageQueue queue : broker.queueList()) {
      typesByName.put(queue.getName(), queue.getQueueType());
    }
    List<String> entries = new ArrayList<>();
    typesByName.forEach((name, type) -> entries.add(name + " (" + type + ")"));
    System.out.println("Queues: " + joinOrNone(entries));
  }

  private void bindToQueue() throws RemoteException, OperationFailedException {
    String queueName = askForOpenedQueueName();
    openedQueues.get(queueName).bind(client);
    System.out.println("Bound to queue \"" + queueName + "\"");
  }

  private void unbindFromQueue() throws RemoteException, OperationFailedException {
    String queueName = askForOpenedQueueName();
    openedQueues.get(queueName).unbind(client);
    System.out.println("Unbound from queue \"" + queueName + "\"");
  }

  private void printQueueClients() throws RemoteException, OperationFailedException {
    String queueName = askForOpenedQueueName();
    Collection<ClientCallback> boundClients = openedQueues.get(queueName).boundClients();
    System.out.println("Clients bound to \"" + queueName + "\": " + joinNames(boundClients));
  }

  private void sendGeneratedString() throws RemoteException, OperationFailedException {
    String queueName = askForOpenedQueueName();
    String text = nextGeneratedString();
    openedQueues.get(queueName).send(serialize(text));
    System.out.println("Sent string \"" + text + "\" to queue \"" + queueName + "\"");
  }

  private void sendNewObject() throws RemoteException, OperationFailedException {
    String[] answer =
        askFor("Enter the queue name and the fully qualified name (package.Class) of the class", 2);
    String queueName = requireOpenedQueue(answer[0]);
    Object payload = instantiate(answer[1]);
    openedQueues.get(queueName).send(serialize(payload));
    System.out.println(
        "Sent object " + payload + " of class " + answer[1] + " to queue \"" + queueName + "\"");
  }

  // ---------------------------------------------------------------------------
  // Load tracking
  // ---------------------------------------------------------------------------

  private void acknowledgeOneMessage() throws RemoteException {
    broker.acknowledge(client);
    System.out.println("Acknowledged one message");
  }

  /** Lists counts sorted by client name, because the broker returns them in no particular order. */
  private void printPendingMessages() throws RemoteException {
    Map<String, Integer> pendingByName = new TreeMap<>();
    for (Map.Entry<ClientCallback, Integer> entry : broker.pendingMessageCounts().entrySet()) {
      pendingByName.put(entry.getKey().getName(), entry.getValue());
    }
    List<String> entries = new ArrayList<>();
    pendingByName.forEach((name, pending) -> entries.add(name + "=" + pending));
    System.out.println("Pending messages: " + joinOrNone(entries));
  }

  // ---------------------------------------------------------------------------
  // Input helpers
  // ---------------------------------------------------------------------------

  /**
   * Prints a request and reads the answer from the next line, as words separated by spaces.
   *
   * @param expectedWords how many words the answer must have
   */
  private String[] askFor(String request, int expectedWords) throws OperationFailedException {
    System.out.println(request + ":");
    if (!input.hasNextLine()) {
      throw new OperationFailedException("The input ended before the answer");
    }
    String answer = input.nextLine().trim();
    String[] words = answer.isEmpty() ? new String[0] : answer.split("\\s+");
    if (words.length != expectedWords) {
      throw new OperationFailedException(
          "Expected " + expectedWords + " word(s) separated by spaces, got \"" + answer + "\"");
    }
    return words;
  }

  private String askForOpenedQueueName() throws OperationFailedException {
    return requireOpenedQueue(askFor("Enter the queue name", 1)[0]);
  }

  /** Checks that this console opened the queue, because queues are only reachable through it. */
  private String requireOpenedQueue(String queueName) throws OperationFailedException {
    if (!openedQueues.containsKey(queueName)) {
      throw new OperationFailedException(
          "Unknown queue \"" + queueName + "\": open it first with openQueue");
    }
    return queueName;
  }

  private static QueueType parseQueueType(String typeName) throws OperationFailedException {
    try {
      return QueueType.valueOf(typeName);
    } catch (IllegalArgumentException e) {
      throw new OperationFailedException(
          "Unknown queue type \"" + typeName + "\": use PUBLISH_SUBSCRIBE or PRODUCER_CONSUMER");
    }
  }

  // ---------------------------------------------------------------------------
  // Payload helpers
  // ---------------------------------------------------------------------------

  /** Returns a string of one repeated letter, using the next letter every time. */
  private String nextGeneratedString() {
    String text = String.valueOf(nextLetter).repeat(GENERATED_STRING_LENGTH);
    nextLetter++;
    return text;
  }

  /** Creates an object of any class with a public constructor without arguments. */
  private static Object instantiate(String className) throws OperationFailedException {
    try {
      return Class.forName(className).getConstructor().newInstance();
    } catch (ReflectiveOperationException e) {
      throw new OperationFailedException(
          "Cannot create an object of class \"" + className + "\": " + e);
    }
  }

  private byte[] serialize(Object payload) throws OperationFailedException {
    try {
      return client.serializePayload(payload);
    } catch (IOException e) {
      throw new OperationFailedException(
          "Cannot serialize an object of class " + payload.getClass().getName() + ": " + e);
    }
  }

  // ---------------------------------------------------------------------------
  // Output helpers
  // ---------------------------------------------------------------------------

  private static String joinNames(Collection<ClientCallback> clients) throws RemoteException {
    List<String> names = new ArrayList<>();
    for (ClientCallback remoteClient : clients) {
      names.add(remoteClient.getName());
    }
    return joinOrNone(names);
  }

  private static String joinOrNone(List<String> items) {
    return items.isEmpty() ? "(none)" : String.join(", ", items);
  }

  private static void exitWithError(String problem, Exception cause) {
    System.err.println("Console error: " + problem + ": " + cause);
    System.exit(1);
  }

  /**
   * An operation that could not be completed because of the user's input or a local problem. The
   * console reports it and waits for the next operation.
   */
  private static final class OperationFailedException extends Exception {

    private static final long serialVersionUID = 1L;

    OperationFailedException(String message) {
      super(message);
    }
  }
}
