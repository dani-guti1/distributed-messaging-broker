package messaging.protocol;

import java.rmi.Remote;
import java.rmi.RemoteException;

/**
 * Remote interface of a client, which the broker calls back into.
 *
 * <p>Delivery follows a push model: the broker does not store messages. It hands each message to
 * the client immediately by calling {@link #deliver}, and the client keeps it locally until the
 * application asks for it.
 *
 * <p>Part of the remote contract shared by the broker and every client. Changing it requires
 * rebuilding and redeploying both sides.
 */
public interface ClientCallback extends Remote {

  /** Name the client was created with, used to identify it when debugging. */
  String getName() throws RemoteException;

  /**
   * Hands a message to this client. Called by the broker, never by the application.
   *
   * @param queue name of the queue the message was sent to, or {@code null} for a broadcast
   * @param message the payload, serialized by the sender
   */
  void deliver(String queue, byte[] message) throws RemoteException;
}
