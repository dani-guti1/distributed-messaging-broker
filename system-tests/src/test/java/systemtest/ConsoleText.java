package systemtest;

/**
 * Every piece of text the system tests expect the programs to print, taken from the
 * expected outputs in the spec ({@code docs/mq-2025.html}).
 *
 * <p>Kept in one place on purpose: when the console output is translated to English, this is the
 * only file the system tests need changed.
 */
final class ConsoleText {

  private ConsoleText() {}

  // ---------------------------------------------------------------------------
  // Interactive console (apps.Test)
  // ---------------------------------------------------------------------------

  static final String PROMPT = "Introduzca operacion (Ctrl-D para terminar)";
  static final String PROMPT_OPERATIONS_LINE = "\toperaciones: ";

  static final String CLIENT_ADDED = "addClient completado";
  static final String CLIENT_REMOVED = "removeClient completado";
  static final String CLIENT_LIST_HEADER = "Client List";
  static final String QUEUE_LIST_HEADER = "Queue List";
  static final String QUEUE_CREATION_FAILED = "Error al crear la cola";
  static final String BOUND = "Se ha realizado la operación bind";
  static final String UNBOUND = "Se ha realizado la operación unbind";
  static final String ACKNOWLEDGED = "se ha realizado ack";
  static final String POLL_HEADER = "Mensaje recibido (en caso de que haya)";

  /** Marker present in every printed message, used to check that a poll returned nothing. */
  static final String ANY_RECEIVED_MESSAGE = "\tcola \"";

  /** Class sent by broadcastClass and sendClass in the scenarios of the spec. */
  static final String POINT_CLASS = "apps.Point";

  static String version(int version) {
    return "getVersion ha devuelto: " + version;
  }

  /** The line listing clients, as clientList and queueClientList print it. */
  static String clientLine(String... clientNames) {
    StringBuilder line = new StringBuilder();
    for (String clientName : clientNames) {
      line.append("  Client ").append(clientName);
    }
    return line.toString();
  }

  static String queueEntry(String queueName, String queueType) {
    return "  Queue " + queueName + " type " + queueType;
  }

  static String queueClientListHeader(String queueName) {
    return queueName + " Client List";
  }

  static String queueCreated(String queueName, String queueType) {
    return "Se ha creado la cola \"" + queueName + "\" de tipo " + queueType;
  }

  static String broadcastStringSent(String payload) {
    return "Se ha hecho broadcast del string \"" + payload + "\"";
  }

  static String sendStringSent(String payload) {
    return "Se ha hecho send del string \"" + payload + "\"";
  }

  /** Pattern of the confirmation of broadcastClass; group 1 is the object as printed. */
  static String broadcastObjectSentPattern(String className) {
    return "Se ha hecho broadcast del objeto (.*) de la clase " + className.replace(".", "\\.");
  }

  /** Pattern of the confirmation of sendClass; group 1 is the object as printed. */
  static String sendObjectSentPattern(String className) {
    return "Se ha hecho send del objeto (.*) de la clase " + className.replace(".", "\\.");
  }

  static String pendingCount(String clientName, int pendingMessages) {
    return "Client " + clientName + " length " + pendingMessages;
  }

  /**
   * The text the console sends with sendString and broadcastString: 32 copies of one letter. Each
   * console starts at 'A' and moves to the next letter after every send.
   */
  static String generatedString(char letter) {
    return String.valueOf(letter).repeat(32);
  }

  // ---------------------------------------------------------------------------
  // Received messages (apps.Test poll and apps.Receiver)
  // ---------------------------------------------------------------------------

  /**
   * How a received message is printed.
   *
   * @param queueName the queue, or {@code null} for a broadcast (printed as "null")
   * @param className the fully qualified class of the payload
   */
  static String receivedMessage(String queueName, String payload, String className) {
    return "\tcola \"" + queueName + "\" mensaje \"" + payload + "\" clase \"class " + className
        + "\"";
  }

  // ---------------------------------------------------------------------------
  // Example programs (apps.Sender and apps.Receiver)
  // ---------------------------------------------------------------------------

  static final String SENDER_DONE = "All example messages sent";

  static String receiverConnected(int version) {
    return "Connected to broker version " + version;
  }

  /**
   * How Receiver prints a received message.
   *
   * @param queueName the queue, or {@code null} for a broadcast (printed as "(broadcast)")
   * @param className the fully qualified class of the payload
   */
  static String receiverMessage(String queueName, String payload, String className) {
    String source = queueName == null ? "(broadcast)" : queueName;
    return "\tqueue \"" + source + "\" message \"" + payload + "\" class " + className;
  }
}
