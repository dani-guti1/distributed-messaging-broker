package messaging.protocol;

import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.Collection;

/**
 * Remote interface of a message queue living in the broker.
 *
 * <p>Clients never create queues directly: they get a reference from
 * {@link MessageServer#openQueue}. Every reference to a queue with the same name points to the same
 * remote object, so bindings and messages are shared by all the clients that opened it.
 *
 * <p>Part of the remote contract shared by the broker and every client. Changing it requires
 * rebuilding and redeploying both sides.
 */
public interface MessageQueue extends Remote {

  /** Name the queue was created with. */
  String getName() throws RemoteException;

  /** How the queue distributes its messages among the bound clients. */
  QueueType getQueueType() throws RemoteException;

  /**
   * Subscribes a client to this queue, so it starts receiving the messages sent to it. Binding a
   * client that is already bound has no effect.
   */
  void bind(ClientCallback client) throws RemoteException;

  /** Unsubscribes a client from this queue. Unbinding a client that is not bound has no effect. */
  void unbind(ClientCallback client) throws RemoteException;

  /** Clients currently bound to this queue, in the order they bound. Intended for debugging. */
  Collection<ClientCallback> boundClients() throws RemoteException;

  /**
   * Sends a message to the queue, which delivers it right away according to its {@link
   * QueueType}. A message sent to a queue with no bound clients is discarded.
   *
   * <p>The call returns once the message has been delivered.
   *
   * @param message the payload, already serialized by the sender. The broker never deserializes
   *     it, see {@link MessageServer#broadcast}
   */
  void send(byte[] message) throws RemoteException;
}
