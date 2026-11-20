package messaging.broker;

import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import messaging.protocol.ClientCallback;
import messaging.protocol.MessageQueue;
import messaging.protocol.MessageServer;
import messaging.protocol.QueueType;

/**
 * The broker: the single process that knows every registered client and every queue, and routes
 * messages between clients.
 *
 * <p>It never stores messages. Each one is pushed to its receivers as soon as it arrives, by
 * calling back into them through {@link ClientCallback#deliver}.
 *
 * <p>Remote methods that touch the broker's state are {@code synchronized}, because any number of
 * clients may call them at the same time.
 */
public class Broker extends UnicastRemoteObject implements MessageServer {

  /** Queue name the receivers of a broadcast see, since a broadcast belongs to no queue. */
  private static final String NO_QUEUE = null;

  // UnicastRemoteObject is Serializable, but an exported object is never serialized: RMI sends its
  // stub instead. The UID only satisfies the compiler, and the fields below are marked transient
  // for the same reason.
  private static final long serialVersionUID = 1L;

  /** Clients that receive broadcasts, in registration order. */
  private final transient List<ClientCallback> registeredClients = new ArrayList<>();

  private final transient Map<String, QueueImpl> queuesByName = new HashMap<>();

  /** Shared with every queue, so that queue deliveries count towards each client's load too. */
  private final transient PendingMessageCounter pendingMessages = new PendingMessageCounter();

  /** Creates and exports the broker. It still has to be registered, see {@link #main}. */
  public Broker() throws RemoteException {}

  // ---------------------------------------------------------------------------
  // Startup
  // ---------------------------------------------------------------------------

  /**
   * Starts a broker and registers it in the RMI registry running on this machine.
   *
   * <p>The process keeps running after this method returns: the exported broker keeps RMI's
   * threads alive, waiting for remote calls.
   *
   * @param args the port of the RMI registry
   */
  public static void main(String[] args) {
    if (args.length != 1) {
      System.err.println("Usage: Broker <registryPort>");
      return;
    }
    try {
      int registryPort = Integer.parseInt(args[0]);
      Registry registry = LocateRegistry.getRegistry(registryPort);
      registry.rebind(MessageServer.REGISTRY_NAME, new Broker());
      System.out.println(
          "Broker ready, registered as \"" + MessageServer.REGISTRY_NAME + "\" on registry port "
              + registryPort);
    } catch (RemoteException | NumberFormatException e) {
      System.err.println("Broker failed to start: " + e);
      System.exit(1);
    }
  }

  @Override
  public int getProtocolVersion() {
    return MessageServer.PROTOCOL_VERSION;
  }

  // ---------------------------------------------------------------------------
  // Registered clients
  // ---------------------------------------------------------------------------

  @Override
  public synchronized void addClient(ClientCallback client) {
    if (!registeredClients.contains(client)) {
      registeredClients.add(client);
      pendingMessages.track(client);
    }
  }

  @Override
  public synchronized void removeClient(ClientCallback client) {
    registeredClients.remove(client);
    pendingMessages.untrack(client);
    // The client stays bound to its queues: binding is managed per queue, with bind and unbind.
  }

  /**
   * Returns a copy: RMI serializes the return value after this method has released the lock, when
   * the live list could already be changing.
   */
  @Override
  public synchronized Collection<ClientCallback> registeredClients() {
    return new ArrayList<>(registeredClients);
  }

  /**
   * Holding the lock while delivering means every client receives broadcasts in the same order,
   * at the cost of one slow client delaying the others.
   */
  @Override
  public synchronized void broadcast(byte[] message) throws RemoteException {
    for (ClientCallback client : registeredClients) {
      client.deliver(NO_QUEUE, message);
      pendingMessages.recordDeliveryTo(client);
    }
  }

  // ---------------------------------------------------------------------------
  // Queues
  // ---------------------------------------------------------------------------

  @Override
  public synchronized MessageQueue openQueue(String name, QueueType type) throws RemoteException {
    QueueImpl existingQueue = queuesByName.get(name);
    if (existingQueue == null) {
      QueueImpl newQueue = new QueueImpl(name, type, pendingMessages);
      queuesByName.put(name, newQueue);
      return newQueue;
    }
    return existingQueue.getQueueType() == type ? existingQueue : null;
  }

  /**
   * Returns a copy in a list: the map's {@code values()} view is not serializable, so it cannot be
   * sent to a remote caller.
   */
  @Override
  public synchronized Collection<MessageQueue> queueList() {
    return new ArrayList<>(queuesByName.values());
  }

  // ---------------------------------------------------------------------------
  // Load tracking
  // ---------------------------------------------------------------------------

  @Override
  public Map<ClientCallback, Integer> pendingMessageCounts() {
    return pendingMessages.snapshot();
  }

  @Override
  public void acknowledge(ClientCallback client) {
    pendingMessages.acknowledge(client);
  }
}
