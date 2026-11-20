package messaging.protocol;

import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.Collection;
import java.util.Map;

/**
 * Remote interface of the broker, the single process that routes messages between clients.
 *
 * <p>The broker registers itself in the RMI registry under the name {@link #REGISTRY_NAME}.
 * Clients look it up there to get this interface.
 *
 * <p>All remote methods may be called concurrently by many clients.
 *
 * <p>Part of the remote contract shared by the broker and every client. Changing it requires
 * rebuilding and redeploying both sides.
 */
public interface MessageServer extends Remote {

  /** Name under which the broker registers itself in the RMI registry, and clients look it up. */
  String REGISTRY_NAME = "MessageBroker";

  /** Version of this contract. Lets a client check that it talks to a compatible broker. */
  int PROTOCOL_VERSION = 1;

  /** Returns {@link #PROTOCOL_VERSION}. */
  int getProtocolVersion() throws RemoteException;

  // ---------------------------------------------------------------------------
  // Registered clients
  // ---------------------------------------------------------------------------

  /**
   * Registers a client, so that it receives broadcasts and the broker tracks its pending messages.
   * Registering a client twice has no effect.
   *
   * @param client the client's remote reference, through which the broker delivers messages
   */
  void addClient(ClientCallback client) throws RemoteException;

  /** Unregisters a client. It no longer receives broadcasts and its pending count is dropped. */
  void removeClient(ClientCallback client) throws RemoteException;

  /** Registered clients, in registration order. Intended for debugging. */
  Collection<ClientCallback> registeredClients() throws RemoteException;

  /**
   * Delivers a message to every registered client, the sender included if it is registered. The
   * message reaches each client with a {@code null} queue name.
   *
   * <p>Messages travel as bytes serialized by the sender, never as objects. With objects, the
   * broker's JVM would need the class of every payload anyone might send, which is only possible by
   * downloading code from remote sources at run time, a security risk. As bytes, the payload is
   * opaque to the broker and only the receivers need its class.
   *
   * <p>The call returns once every client has received the message.
   */
  void broadcast(byte[] message) throws RemoteException;

  // ---------------------------------------------------------------------------
  // Queues
  // ---------------------------------------------------------------------------

  /**
   * Creates a queue or, if one with this name already exists, opens it.
   *
   * @return the queue, or {@code null} if a queue with this name exists with a different type
   */
  MessageQueue openQueue(String name, QueueType type) throws RemoteException;

  /** All existing queues. Intended for debugging. */
  Collection<MessageQueue> queueList() throws RemoteException;

  // ---------------------------------------------------------------------------
  // Load tracking
  // ---------------------------------------------------------------------------

  /**
   * Number of pending messages per registered client: messages delivered to it, through broadcasts
   * or queues, that it has not acknowledged yet. Intended for debugging.
   */
  Map<ClientCallback, Integer> pendingMessageCounts() throws RemoteException;

  /**
   * Tells the broker that the client has finished processing one delivered message, so it has one
   * message fewer pending. The broker uses these counts to pick the least-loaded consumer of a
   * {@link QueueType#PRODUCER_CONSUMER} queue.
   *
   * <p>Polling a message does not acknowledge it: the application decides when processing ends.
   */
  void acknowledge(ClientCallback client) throws RemoteException;
}
