package messaging.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.net.ServerSocket;
import java.rmi.NoSuchObjectException;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import messaging.broker.Broker;
import messaging.protocol.Client;
import messaging.protocol.MQSrv;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

/**
 * Base class for end-to-end tests: every test runs against a fresh RMI registry and a real broker,
 * both started inside the test JVM.
 *
 * <p>Running everything in one JVM still exercises the real RMI path. Exported objects are always
 * passed as remote stubs, even locally, so the broker calls back into clients through RMI exactly
 * as it does when the processes run on different machines.
 */
abstract class BrokerTestFixture {

  /** Name under which the broker registers itself, as {@code Broker.main} does. */
  private static final String BROKER_REGISTRY_NAME = "MQ";

  private static final String REGISTRY_HOST = "localhost";

  private Registry registry;
  private Broker brokerImplementation;
  private int registryPort;
  private final List<MQClient> connectedClients = new ArrayList<>();

  /** Remote reference to the broker, obtained through the registry like a real client would. */
  protected MQSrv broker;

  // ---------------------------------------------------------------------------
  // Lifecycle
  // ---------------------------------------------------------------------------

  @BeforeEach
  void startRegistryAndBroker() throws Exception {
    registryPort = findFreePort();
    registry = LocateRegistry.createRegistry(registryPort);
    brokerImplementation = new Broker();
    registry.rebind(BROKER_REGISTRY_NAME, brokerImplementation);
    broker = (MQSrv) registry.lookup(BROKER_REGISTRY_NAME);
  }

  /**
   * Unexports every object the test created. Otherwise the RMI runtime keeps them alive and the
   * next test's broker would share the JVM with stale clients still listening.
   */
  @AfterEach
  void stopRegistryAndBroker() throws NoSuchObjectException {
    for (MQClient client : connectedClients) {
      UnicastRemoteObject.unexportObject(client, true);
    }
    UnicastRemoteObject.unexportObject(brokerImplementation, true);
    UnicastRemoteObject.unexportObject(registry, true);
  }

  // ---------------------------------------------------------------------------
  // Helpers for tests
  // ---------------------------------------------------------------------------

  /** Creates a client that is not connected yet. It is unexported after the test. */
  protected MQClient createClient(String name) throws RemoteException {
    MQClient client = new MQClient(name);
    connectedClients.add(client);
    return client;
  }

  /** Creates a client and connects it to the broker, without registering it with addClient. */
  protected MQClient connectClient(String name) throws Exception {
    MQClient client = createClient(name);
    assertNotNull(
        client.MQconnect(REGISTRY_HOST, Integer.toString(registryPort)),
        "client could not connect to the broker");
    return client;
  }

  /** Creates, connects and registers a client, so that it receives broadcasts. */
  protected MQClient connectAndAddClient(String name) throws Exception {
    MQClient client = connectClient(name);
    broker.addClient(client);
    return client;
  }

  /** Pending-message counts reported by the broker, keyed by client name for readable asserts. */
  protected Map<String, Integer> pendingMessageCountsByClientName() throws RemoteException {
    Map<String, Integer> countsByName = new HashMap<>();
    for (Map.Entry<Client, Integer> entry : broker.clientsQueueLength().entrySet()) {
      countsByName.put(entry.getKey().getName(), entry.getValue());
    }
    return countsByName;
  }

  /** Names of the given remote clients, in the order the broker returned them. */
  protected static List<String> namesOf(Iterable<Client> clients) throws RemoteException {
    List<String> names = new ArrayList<>();
    for (Client client : clients) {
      names.add(client.getName());
    }
    return names;
  }

  /**
   * Polls the next message and checks where it came from and what it holds.
   *
   * @param expectedQueue the queue name, or {@code null} for a broadcast
   * @return the deserialized payload, for further checks
   */
  protected static Object assertNextMessage(
      MQClient client, String expectedQueue, Object expectedPayload) throws Exception {
    Message message = client.poll();
    assertNotNull(message, "expected a message for " + client.getName() + " but the inbox is empty");
    assertEquals(expectedQueue, message.getQueue());
    Object payload = message.getMessage();
    assertEquals(expectedPayload, payload);
    return payload;
  }

  protected static void assertInboxEmpty(MQClient client) throws RemoteException {
    assertNull(client.poll(), "expected no more messages for " + client.getName());
  }

  /** Serializes a payload exactly as the client applications do before sending it. */
  protected static byte[] serialize(MQClient client, Object payload) throws IOException {
    return client.serializeMessage(payload);
  }

  protected static int findFreePort() throws IOException {
    // Asking the OS for port 0 yields a free ephemeral port. Tests then never collide with a
    // registry the developer may be running by hand on the usual port.
    try (ServerSocket socket = new ServerSocket(0)) {
      return socket.getLocalPort();
    }
  }
}
