package messaging.apps;

import java.io.Serializable;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

/**
 * A user-defined class sent by the example programs and the console, to show that any
 * serializable class can travel as a message, not just the standard library's.
 *
 * <p>Receivers need this class on their classpath to deserialize it. The broker does not, because
 * it only handles the serialized bytes.
 */
public final class Point implements Serializable {

  private static final long serialVersionUID = 1L;

  private final int x;
  private final int y;

  public Point(int x, int y) {
    this.x = x;
    this.y = y;
  }

  /**
   * Creates a point with random coordinates. The interactive console needs a constructor without
   * arguments, because it creates the objects it sends by reflection, from a class name.
   */
  public Point() {
    this(ThreadLocalRandom.current().nextInt(), ThreadLocalRandom.current().nextInt());
  }

  public int getX() {
    return x;
  }

  public int getY() {
    return y;
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof Point point && x == point.x && y == point.y;
  }

  @Override
  public int hashCode() {
    return Objects.hash(x, y);
  }

  /** Formats the point as {@code (x,y)}. */
  @Override
  public String toString() {
    return "(" + x + "," + y + ")";
  }
}
