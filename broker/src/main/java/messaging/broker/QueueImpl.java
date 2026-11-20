package messaging.broker;

import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import messaging.protocol.ClientCallback;
import messaging.protocol.MessageQueue;
import messaging.protocol.QueueType;

/**
 * A message queue: the clients bound to it, and how it distributes each message among them.
 *
 * <p>Each queue is its own remote object, exported when constructed. Clients receive a stub of it
 * from {@link Broker#openQueue} and call it directly, without going through the broker.
 *
 * <p>Every remote method is {@code synchronized}, because many clients may use the same queue
 * concurrently. Without it, a {@code bind} during a {@code send} would modify the list of bound
 * clients while it is being iterated.
 */
final class QueueImpl extends UnicastRemoteObject implements MessageQueue {

  // UnicastRemoteObject is Serializable, but an exported object is never serialized: RMI sends its
  // stub instead. The UID only satisfies the compiler, and the fields below are marked transient
  // for the same reason.
  private static final long serialVersionUID = 1L;

  private final String name;
  private final QueueType type;
  private final transient PendingMessageCounter pendingMessages;

  /** Bound clients in the order they bound, which decides ties between consumers. */
  private final transient List<ClientCallback> boundClients = new ArrayList<>();

  /**
   * Creates and exports a queue.
   *
   * @param pendingMessages the broker's shared counter, updated on every delivery
   */
  QueueImpl(String name, QueueType type, PendingMessageCounter pendingMessages)
      throws RemoteException {
    this.name = name;
    this.type = type;
    this.pendingMessages = pendingMessages;
  }

  // ---------------------------------------------------------------------------
  // Identity
  // ---------------------------------------------------------------------------

  @Override
  public String getName() {
    return name;
  }

  @Override
  public QueueType getQueueType() {
    return type;
  }

  // ---------------------------------------------------------------------------
  // Bound clients
  // ---------------------------------------------------------------------------

  @Override
  public synchronized void bind(ClientCallback client) {
    if (!boundClients.contains(client)) {
      boundClients.add(client);
    }
  }

  @Override
  public synchronized void unbind(ClientCallback client) {
    boundClients.remove(client);
  }

  /**
   * Returns a copy: RMI serializes the return value after this method has released the lock, when
   * the live list could already be changing.
   */
  @Override
  public synchronized Collection<ClientCallback> boundClients() {
    return new ArrayList<>(boundClients);
  }

  // ---------------------------------------------------------------------------
  // Delivery
  // ---------------------------------------------------------------------------

  /**
   * Delivers the message according to the queue type. Holding the lock while delivering means
   * every bound client receives this queue's messages in the same order.
   */
  @Override
  public synchronized void send(byte[] message) throws RemoteException {
    if (boundClients.isEmpty()) {
      return;
    }
    switch (type) {
      case PUBLISH_SUBSCRIBE -> deliverToEveryBoundClient(message);
      case PRODUCER_CONSUMER -> deliverToLeastLoadedBoundClient(message);
    }
  }

  private void deliverToEveryBoundClient(byte[] message) throws RemoteException {
    for (ClientCallback client : boundClients) {
      deliverTo(client, message);
    }
  }

  private void deliverToLeastLoadedBoundClient(byte[] message) throws RemoteException {
    deliverTo(pendingMessages.findLeastLoaded(boundClients), message);
  }

  private void deliverTo(ClientCallback client, byte[] message) throws RemoteException {
    client.deliver(name, message);
    pendingMessages.recordDeliveryTo(client);
  }
}
