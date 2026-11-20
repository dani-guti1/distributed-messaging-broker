package messaging.systemtest;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

/**
 * One process of the messaging system (registry, broker or client), started from a script in
 * {@code scripts/}.
 *
 * <p>Everything the process prints, on both stdout and stderr, goes to a single text file. That
 * file plays the role of the terminal window you would watch when testing by hand: tests read it to
 * know what happened, and it stays on disk after the run for inspection.
 */
final class ManagedProcess {

  /** How long to wait for a process to print what we expect before failing the test. */
  static final Duration OUTPUT_TIMEOUT = Duration.ofSeconds(15);

  private static final Duration POLL_INTERVAL = Duration.ofMillis(20);
  private static final Duration SHUTDOWN_GRACE_PERIOD = Duration.ofSeconds(5);

  private final String name;
  private final Process process;
  private final Path outputFile;
  private final BufferedWriter input;

  private ManagedProcess(String name, Process process, Path outputFile) {
    this.name = name;
    this.process = process;
    this.outputFile = outputFile;
    this.input = process.outputWriter(StandardCharsets.UTF_8);
  }

  /**
   * Runs a script from the project root with the given arguments.
   *
   * @param name a short label for error messages, such as {@code "broker"} or {@code "CL1"}
   */
  static ManagedProcess start(
      String name, Path projectRoot, Path outputFile, String script, String... arguments)
      throws IOException {
    String[] command = new String[arguments.length + 2];
    command[0] = "sh";
    command[1] = script;
    System.arraycopy(arguments, 0, command, 2, arguments.length);

    ProcessBuilder builder =
        new ProcessBuilder(command)
            .directory(projectRoot.toFile())
            .redirectErrorStream(true)
            .redirectOutput(outputFile.toFile());
    // The console prints accented Spanish text. Force UTF-8 so the output file reads the same
    // whatever locale the machine running the tests uses.
    builder.environment().put("LC_ALL", "C.UTF-8");

    return new ManagedProcess(name, builder.start(), outputFile);
  }

  // ---------------------------------------------------------------------------
  // Input and output
  // ---------------------------------------------------------------------------

  /** Types lines into the process, as if they were entered in its terminal. */
  void typeLines(String... lines) throws IOException {
    for (String line : lines) {
      input.write(line);
      input.newLine();
    }
    input.flush();
  }

  /** Everything the process has printed so far. */
  String output() {
    try {
      return Files.readString(outputFile, StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /**
   * Waits until the process output satisfies a condition.
   *
   * @param description what we are waiting for, used in the failure message
   * @return the output at the moment the condition held
   */
  String awaitOutput(String description, Predicate<String> condition) throws InterruptedException {
    Instant deadline = Instant.now().plus(OUTPUT_TIMEOUT);
    while (Instant.now().isBefore(deadline)) {
      String output = output();
      if (condition.test(output)) {
        return output;
      }
      if (!process.isAlive()) {
        throw new AssertionError(name + " exited before printing " + description + seeOutput());
      }
      Thread.sleep(POLL_INTERVAL.toMillis());
    }
    throw new AssertionError("timed out waiting for " + name + " to print " + description
        + seeOutput());
  }

  /** Waits for the process to finish on its own, for programs that are not interactive. */
  void awaitExit(Duration timeout) throws InterruptedException {
    if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
      throw new AssertionError(name + " did not exit within " + timeout + seeOutput());
    }
  }

  // ---------------------------------------------------------------------------
  // Shutdown
  // ---------------------------------------------------------------------------

  /** Stops the process, politely first and forcibly if it does not exit in time. */
  void stop() throws InterruptedException {
    // The scripts end in exec, so the script's process is the JVM itself. Its descendants are
    // stopped too, in case a script is ever changed to keep a child process.
    process.descendants().forEach(ProcessHandle::destroy);
    process.destroy();
    if (!process.waitFor(SHUTDOWN_GRACE_PERIOD.toMillis(), TimeUnit.MILLISECONDS)) {
      process.descendants().forEach(ProcessHandle::destroyForcibly);
      process.destroyForcibly();
    }
  }

  String name() {
    return name;
  }

  Path outputFile() {
    return outputFile;
  }

  private String seeOutput() {
    return " (full output in " + outputFile + ")";
  }
}
