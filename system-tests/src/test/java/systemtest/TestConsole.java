package systemtest;

import java.io.IOException;

/**
 * A running instance of the interactive console {@code apps.Test}, driven the way a person drives
 * it from a terminal: type a command, wait for the answer, then type the next one.
 */
final class TestConsole {

  private final ManagedProcess process;

  /** How much of the output earlier commands already consumed. */
  private int consumedOutputLength = 0;

  TestConsole(ManagedProcess process) throws InterruptedException {
    this.process = process;
    // Skip the first prompt, so the next call to execute returns only that command's output.
    takeOutputUntilNextPrompt();
  }

  /**
   * Types a command followed by the lines it asks for, and waits for the console to finish it.
   *
   * <p>Each command must complete before the next one is typed. The console creates a new
   * {@code Scanner} over {@code System.in} for every command, and a {@code Scanner} reads ahead:
   * lines typed too early would be swallowed by the previous command's scanner and lost.
   *
   * @param command an operation such as {@code "createQueue"}
   * @param answers the lines the operation asks for, such as {@code "Q1 PUBSUB"}
   * @return what the console printed for this command, without the prompt that follows it
   */
  String execute(String command, String... answers) throws IOException, InterruptedException {
    String[] lines = new String[answers.length + 1];
    lines[0] = command;
    System.arraycopy(answers, 0, lines, 1, answers.length);
    process.typeLines(lines);
    return takeOutputUntilNextPrompt();
  }

  String name() {
    return process.name();
  }

  /**
   * Waits for the console to print its prompt again, which means the previous command is done.
   * Returns the output in between and marks it, and the prompt, as consumed.
   */
  private String takeOutputUntilNextPrompt() throws InterruptedException {
    String output =
        process.awaitOutput(
            "its prompt",
            text -> endOfPrompt(text.substring(consumedOutputLength)) >= 0);

    String unconsumed = output.substring(consumedOutputLength);
    String commandOutput = unconsumed.substring(0, unconsumed.indexOf(ConsoleText.PROMPT));
    consumedOutputLength += endOfPrompt(unconsumed);
    return commandOutput;
  }

  /**
   * Position just past a complete prompt in the text, or -1 if there is none yet. The prompt is
   * two lines, printed one at a time, so it is complete only once the second line has ended.
   */
  private static int endOfPrompt(String text) {
    int promptStart = text.indexOf(ConsoleText.PROMPT);
    if (promptStart < 0) {
      return -1;
    }
    int operationsLine = text.indexOf(ConsoleText.PROMPT_OPERATIONS_LINE, promptStart);
    if (operationsLine < 0) {
      return -1;
    }
    int lineEnd = text.indexOf('\n', operationsLine);
    return lineEnd < 0 ? -1 : lineEnd + 1;
  }
}
