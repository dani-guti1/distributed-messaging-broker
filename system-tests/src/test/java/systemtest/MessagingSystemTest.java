package systemtest;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.TestInfo;

/**
 * Base class for system tests. Before every test it starts a fresh RMI registry and broker, each in
 * its own process, exactly as {@code scripts/start-registry.sh} and {@code scripts/run-broker.sh}
 * do by hand. Tests then start client processes and read what each one prints.
 *
 * <p>The output of every process is saved under
 * {@code system-tests/build/system-test-logs/<TestClass>/<testMethod>/<process>.txt}.
 */
abstract class MessagingSystemTest {

  /** Name under which {@code Broker.main} registers the broker. */
  static final String BROKER_REGISTRY_NAME = "MQ";

  static final String REGISTRY_HOST = "localhost";

  private static final Path PROJECT_ROOT = Path.of(requiredProperty("systemTest.projectRoot"));
  private static final Path LOG_ROOT = Path.of(requiredProperty("systemTest.logDirectory"));

  private final List<ManagedProcess> runningProcesses = new ArrayList<>();
  private Path logDirectory;

  /** Port of this test's registry; every process of the test uses it. */
  protected int registryPort;

  // ---------------------------------------------------------------------------
  // Lifecycle
  // ---------------------------------------------------------------------------

  @BeforeEach
  void startRegistryAndBroker(TestInfo testInfo) throws Exception {
    logDirectory = prepareLogDirectory(testInfo);
    registryPort = findFreePort();

    startProcess("registry", "scripts/start-registry.sh", Integer.toString(registryPort));
    awaitRegistryEntry("the registry to accept connections", null);

    startProcess("broker", "scripts/run-broker.sh", Integer.toString(registryPort));
    awaitRegistryEntry("the broker to register as " + BROKER_REGISTRY_NAME, BROKER_REGISTRY_NAME);
  }

  @AfterEach
  void stopAllProcesses() throws InterruptedException {
    // Clients first and the registry last, the reverse of the order in which they started.
    for (int index = runningProcesses.size() - 1; index >= 0; index--) {
      runningProcesses.get(index).stop();
    }
  }

  // ---------------------------------------------------------------------------
  // Starting clients
  // ---------------------------------------------------------------------------

  /** Starts an interactive console ({@code apps.Test}) for a client with the given name. */
  protected TestConsole startConsole(String clientName) throws Exception {
    return new TestConsole(startClientProgram("Test", clientName));
  }

  /**
   * Starts one of the client programs in {@code apps}, like {@code scripts/run-client.sh} does.
   *
   * @param program the class name in {@code apps}, such as {@code "Sender"}
   */
  protected ManagedProcess startClientProgram(String program, String clientName)
      throws IOException {
    return startProcess(
        clientName,
        "scripts/run-client.sh",
        program,
        clientName,
        REGISTRY_HOST,
        Integer.toString(registryPort));
  }

  // ---------------------------------------------------------------------------
  // Assertions on printed output
  // ---------------------------------------------------------------------------

  /** Asserts that the output contains a line exactly equal to the expected one. */
  protected static void assertPrintedLine(String output, String expectedLine) {
    assertTrue(
        linesOf(output).anyMatch(line -> line.equals(expectedLine)),
        () -> "expected the line [" + expectedLine + "] in output:\n" + output);
  }

  /** Asserts that the output contains the expected lines, one after another, in that order. */
  protected static void assertPrintedLinesInOrder(String output, String... expectedLines) {
    List<String> lines = linesOf(output).toList();
    for (int start = 0; start + expectedLines.length <= lines.size(); start++) {
      if (lines.subList(start, start + expectedLines.length).equals(Arrays.asList(expectedLines))) {
        return;
      }
    }
    fail("expected these consecutive lines:\n" + String.join("\n", expectedLines)
        + "\nin output:\n" + output);
  }

  protected static void assertNotPrinted(String output, String unexpectedText) {
    assertTrue(
        !output.contains(unexpectedText),
        () -> "did not expect [" + unexpectedText + "] in output:\n" + output);
  }

  /** Finds the line matching a regular expression and returns its first capturing group. */
  protected static String capturePrinted(String output, String linePattern) {
    Pattern pattern = Pattern.compile(linePattern);
    return linesOf(output)
        .map(pattern::matcher)
        .filter(Matcher::matches)
        .findFirst()
        .orElseThrow(() -> new AssertionError(
            "expected a line matching [" + linePattern + "] in output:\n" + output))
        .group(1);
  }

  /**
   * Splits output into lines without trailing spaces. The console prints some headers with a
   * trailing space ("Client List "), which is invisible in a terminal and irrelevant to the tests.
   */
  private static Stream<String> linesOf(String output) {
    return output.lines().map(String::stripTrailing);
  }

  // ---------------------------------------------------------------------------
  // Helpers
  // ---------------------------------------------------------------------------

  private ManagedProcess startProcess(String name, String script, String... arguments)
      throws IOException {
    Path outputFile = logDirectory.resolve(name + ".txt");
    ManagedProcess process =
        ManagedProcess.start(name, PROJECT_ROOT, outputFile, script, arguments);
    runningProcesses.add(process);
    return process;
  }

  /**
   * Polls the registry until it answers and, if {@code expectedName} is given, lists that name.
   * Neither the registry nor the broker print anything when ready, so asking the registry is the
   * only way to know.
   */
  private void awaitRegistryEntry(String description, String expectedName)
      throws InterruptedException {
    Instant deadline = Instant.now().plus(ManagedProcess.OUTPUT_TIMEOUT);
    while (Instant.now().isBefore(deadline)) {
      try {
        Registry registry = LocateRegistry.getRegistry(REGISTRY_HOST, registryPort);
        List<String> names = Arrays.asList(registry.list());
        if (expectedName == null || names.contains(expectedName)) {
          return;
        }
      } catch (RemoteException notReadyYet) {
        // The registry is still starting up. Try again shortly.
      }
      Thread.sleep(50);
    }
    fail("timed out waiting for " + description + " (process output in " + logDirectory + ")");
  }

  private static Path prepareLogDirectory(TestInfo testInfo) throws IOException {
    String testClass = testInfo.getTestClass().orElseThrow().getSimpleName();
    String testMethod = testInfo.getTestMethod().orElseThrow().getName();
    Path directory = LOG_ROOT.resolve(testClass).resolve(testMethod);
    // Remove the output of an earlier run, so every file belongs to this run.
    if (Files.exists(directory)) {
      try (Stream<Path> oldFiles = Files.list(directory)) {
        for (Path oldFile : oldFiles.toList()) {
          Files.delete(oldFile);
        }
      }
    }
    return Files.createDirectories(directory);
  }

  private static int findFreePort() throws IOException {
    // Port 0 asks the OS for any free port, so tests never collide with a registry the developer
    // may be running by hand on the usual port.
    try (ServerSocket socket = new ServerSocket(0)) {
      return socket.getLocalPort();
    }
  }

  private static String requiredProperty(String name) {
    String value = System.getProperty(name);
    if (value == null) {
      throw new IllegalStateException(
          "system property " + name + " is not set; run the tests through Gradle");
    }
    return value;
  }
}
