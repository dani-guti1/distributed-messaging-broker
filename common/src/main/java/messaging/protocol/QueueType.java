package messaging.protocol;

/**
 * How a queue distributes the messages sent to it among the clients bound to it.
 *
 * <p>Part of the remote contract shared by the broker and every client.
 */
public enum QueueType {

  /** Publish/subscribe: every message is delivered to every bound client. */
  PUBLISH_SUBSCRIBE,

  /**
   * Producer/consumer: every message is delivered to exactly one bound client, the one with the
   * fewest pending (unacknowledged) messages. Spreads work among consumers.
   */
  PRODUCER_CONSUMER
}
