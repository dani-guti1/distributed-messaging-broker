package messaging.client;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectOutputStream;
import java.rmi.NotBoundException;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.util.ArrayDeque;
import java.util.Queue;
import messaging.protocol.Client;
import messaging.protocol.MQSrv;

/**
 * The client library: what an application uses to talk to the messaging system.
 *
 * <p>It plays two roles at once:
 *
 * <ul>
 *   <li>Towards the application, it offers the local API: connect to the broker, serialize
 *       payloads and {@link #poll} received messages.
 *   <li>Towards the broker, it is a remote object implementing {@link Client}. The application
 *       passes it to {@code addClient} or {@code bind}, and the broker then pushes messages to it
 *       by calling {@link #deliver}.
 * </ul>
 *
 * <p>Received messages wait in a local inbox until the application polls them, so the broker
 * never has to store them.
 */
public class MQClient extends UnicastRemoteObject implements Client {

  /** Name under which the broker registers itself. Must match the one in {@code Broker}. */
  private static final String BROKER_REGISTRY_NAME = "MQ";

  // UnicastRemoteObject is Serializable, but an exported object is never serialized: RMI sends its
  // stub instead. The UID only satisfies the compiler, and the inbox is marked transient for the
  // same reason.
  private static final long serialVersionUID = 1L;

  private final String name;

  /** Received messages, oldest first. */
  private final transient Queue<Message> inbox = new ArrayDeque<>();

  /**
   * Creates a client and exports it, so the broker can call it back.
   *
   * @param name identifies the client when debugging, for example in the broker's client list
   */
  public MQClient(String name) throws RemoteException {
    this.name = name;
  }

  // ---------------------------------------------------------------------------
  // Local API for applications
  // ---------------------------------------------------------------------------

  /**
   * Looks up the broker in the RMI registry running at the given address.
   *
   * @param port the registry's port, as text because applications take it from the command line
   * @return a remote reference to the broker
   * @throws RemoteException if the registry cannot be reached
   * @throws NotBoundException if the registry is running but no broker is registered in it
   * @throws NumberFormatException if {@code port} is not a number
   */
  public MQSrv MQconnect(String host, String port) throws RemoteException, NotBoundException {
    Registry registry = LocateRegistry.getRegistry(host, Integer.parseInt(port));
    return (MQSrv) registry.lookup(BROKER_REGISTRY_NAME);
  }

  /**
   * Takes the oldest received message out of the inbox.
   *
   * <p>Polling does not acknowledge the message. Once the application has finished processing it,
   * it should call {@link MQSrv#ack} so the broker knows this client is less loaded.
   *
   * @return the message, or {@code null} if the inbox is empty
   */
  public synchronized Message poll() {
    return inbox.poll();
  }

  /**
   * Serializes a payload into the bytes that {@code broadcast} and {@code send} expect.
   *
   * @param payload must be {@link java.io.Serializable}, and the receivers must have its class
   * @throws java.io.NotSerializableException if the payload, or anything it references, is not
   *     serializable
   */
  public byte[] serializeMessage(Object payload) throws IOException {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    // Closing the object stream flushes its internal buffer into the byte array.
    try (ObjectOutputStream objectStream = new ObjectOutputStream(bytes)) {
      objectStream.writeObject(payload);
    }
    return bytes.toByteArray();
  }

  // ---------------------------------------------------------------------------
  // Remote API, called by the broker
  // ---------------------------------------------------------------------------

  @Override
  public String getName() {
    return name;
  }

  /**
   * Stores a message pushed by the broker until the application polls it.
   *
   * <p>RMI runs this method on one of its own threads while the application may be polling on
   * another, so both methods are {@code synchronized} to keep the inbox consistent.
   */
  @Override
  public synchronized void deliver(String queue, byte[] message) {
    inbox.add(new Message(queue, message));
  }
}
