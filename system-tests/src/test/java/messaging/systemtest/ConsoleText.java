package messaging.systemtest;

/**
 * Every piece of text the system tests expect the programs to print.
 *
 * <p>Kept in one place on purpose: if the programs' output changes, this is the only file the
 * system tests need changed.
 */
final class ConsoleText {

  private ConsoleText() {}

  // ---------------------------------------------------------------------------
  // Interactive console (messaging.apps.InteractiveConsole)
  // ---------------------------------------------------------------------------

  static final String PROMPT = "Enter an operation (Ctrl-D to quit)";

  static final String REGISTERED = "Registered with the broker";
  static final String UNREGISTERED = "Unregistered from the broker";
  static final String ACKNOWLEDGED = "Acknowledged one message";
  static final String NO_MESSAGES = "No messages";

  /** Class sent by broadcastClass and sendClass in the scenarios of the spec. */
  static final String POINT_CLASS = "messaging.apps.Point";

  static String version(int version) {
    return "Broker version: " + version;
  }

  static String registeredClients(String... clientNames) {
    return "Registered clients: " + joinOrNone(clientNames);
  }

  /**
   * @param entries each queue as {@code "name (TYPE)"}, sorted by name like the console prints them
   */
  static String queues(String... entries) {
    return "Queues: " + joinOrNone(entries);
  }

  static String queueReady(String queueName, String queueType) {
    return "Queue \"" + queueName + "\" of type " + queueType + " is ready";
  }

  static String queueTypeConflict(String queueName) {
    return "Error: Cannot open queue \"" + queueName + "\": it already exists with another type";
  }

  static String boundTo(String queueName) {
    return "Bound to queue \"" + queueName + "\"";
  }

  static String unboundFrom(String queueName) {
    return "Unbound from queue \"" + queueName + "\"";
  }

  static String queueClients(String queueName, String... clientNames) {
    return "Clients bound to \"" + queueName + "\": " + joinOrNone(clientNames);
  }

  static String broadcastString(String text) {
    return "Broadcast string \"" + text + "\"";
  }

  static String sentString(String text, String queueName) {
    return "Sent string \"" + text + "\" to queue \"" + queueName + "\"";
  }

  /** Pattern of the confirmation of broadcastClass; group 1 is the object as printed. */
  static String broadcastObjectPattern(String className) {
    return "Broadcast object (.*) of class " + className.replace(".", "\\.");
  }

  /** Pattern of the confirmation of sendClass; group 1 is the object as printed. */
  static String sentObjectPattern(String className, String queueName) {
    return "Sent object (.*) of class " + className.replace(".", "\\.") + " to queue \""
        + queueName + "\"";
  }

  /**
   * @param counts each client as {@code "name=count"}, sorted by name like the console prints them
   */
  static String pendingMessages(String... counts) {
    return "Pending messages: " + joinOrNone(counts);
  }

  /**
   * The text the console sends with sendString and broadcastString: 32 copies of one letter. Each
   * console starts at 'A' and moves to the next letter after every send.
   */
  static String generatedString(char letter) {
    return String.valueOf(letter).repeat(32);
  }

  // ---------------------------------------------------------------------------
  // Received messages (console poll and messaging.apps.Receiver)
  // ---------------------------------------------------------------------------

  /**
   * How a received message is printed.
   *
   * @param queueName the queue, or {@code null} for a broadcast (printed as "(broadcast)")
   * @param className the fully qualified class of the payload
   */
  static String receivedMessage(String queueName, String payload, String className) {
    String source = queueName == null ? "(broadcast)" : queueName;
    return "\tqueue \"" + source + "\" message \"" + payload + "\" class " + className;
  }

  // ---------------------------------------------------------------------------
  // Example programs (messaging.apps.Sender and messaging.apps.Receiver)
  // ---------------------------------------------------------------------------

  static final String SENDER_DONE = "All example messages sent";

  static String receiverConnected(int version) {
    return "Connected to broker version " + version;
  }

  private static String joinOrNone(String... items) {
    return items.length == 0 ? "(none)" : String.join(", ", items);
  }
}
