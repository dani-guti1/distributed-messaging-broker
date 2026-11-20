package messaging.broker;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import messaging.protocol.ClientCallback;

/**
 * Counts, per client, the messages delivered to it that it has not acknowledged yet. This count is
 * the client's load, which producer/consumer queues use to choose who gets each message.
 *
 * <p>Which clients are counted:
 *
 * <ul>
 *   <li>A registered client is counted from registration, starting at zero.
 *   <li>Any other client is counted from the first message delivered to it. This covers clients
 *       bound to a queue without registering. Until then, it counts as having nothing pending.
 * </ul>
 *
 * <p>The broker and every queue share one instance and call it concurrently, so every method is
 * {@code synchronized}. None of them makes remote calls, so holding this lock is always brief.
 */
final class PendingMessageCounter {

  private final Map<ClientCallback, Integer> pendingMessagesByClient = new HashMap<>();

  /** Starts counting a client at zero. A client already counted keeps its current count. */
  synchronized void track(ClientCallback client) {
    pendingMessagesByClient.putIfAbsent(client, 0);
  }

  /** Stops counting a client and forgets its count. */
  synchronized void untrack(ClientCallback client) {
    pendingMessagesByClient.remove(client);
  }

  /** Records that one more message was delivered to the client. */
  synchronized void recordDeliveryTo(ClientCallback client) {
    pendingMessagesByClient.merge(client, 1, Integer::sum);
  }

  /**
   * Records that the client finished processing one message. Acknowledgements from a client that is
   * not counted are ignored.
   *
   * <p>The broker trusts its clients: a client that acknowledges more messages than it received
   * ends up with a negative count, which makes it the preferred consumer.
   */
  synchronized void acknowledge(ClientCallback client) {
    pendingMessagesByClient.computeIfPresent(client, (counted, pending) -> pending - 1);
  }

  /**
   * Returns the candidate with the fewest pending messages. On a tie, the first candidate in the
   * list wins, so a queue favours the clients that bound to it earlier.
   *
   * @param candidates the clients to choose from; must not be empty
   */
  synchronized ClientCallback findLeastLoaded(List<ClientCallback> candidates) {
    ClientCallback leastLoaded = candidates.get(0);
    for (ClientCallback candidate : candidates) {
      if (pendingMessagesOf(candidate) < pendingMessagesOf(leastLoaded)) {
        leastLoaded = candidate;
      }
    }
    return leastLoaded;
  }

  /** A copy of every count, safe to return to remote callers. */
  synchronized Map<ClientCallback, Integer> snapshot() {
    return new HashMap<>(pendingMessagesByClient);
  }

  private int pendingMessagesOf(ClientCallback client) {
    return pendingMessagesByClient.getOrDefault(client, 0);
  }
}
