package messaging.systemtest;

import java.io.IOException;

/**
 * A running interactive console ({@code messaging.apps.InteractiveConsole}), driven the way a
 * person drives it from a terminal: type an operation, wait for the answer, then type the next
 * one.
 */
final class ConsoleSession {

  private final ManagedProcess process;

  /** How much of the output earlier operations already consumed. */
  private int consumedOutputLength = 0;

  ConsoleSession(ManagedProcess process) throws InterruptedException {
    this.process = process;
    // Skip the banner and first prompt, so execute returns only each operation's own output.
    takeOutputUntilNextPrompt();
  }

  /**
   * Types an operation followed by the lines it asks for, and waits for the console to finish it.
   *
   * <p>Waiting matters for the test, not for the console: the console reads every line in order,
   * but other consoles must only act once this operation has taken effect. The prompt
   * reappearing is the signal that it has.
   *
   * @param operation an operation such as {@code "createQueue"}
   * @param answers the lines the operation asks for, such as {@code "Q1 PUBLISH_SUBSCRIBE"}
   * @return what the console printed for this operation, without the prompt that follows it
   */
  String execute(String operation, String... answers) throws IOException, InterruptedException {
    String[] lines = new String[answers.length + 1];
    lines[0] = operation;
    System.arraycopy(answers, 0, lines, 1, answers.length);
    process.typeLines(lines);
    return takeOutputUntilNextPrompt();
  }

  /**
   * Waits for the console to print its prompt again and returns the output before it. That
   * output and the prompt are marked as consumed.
   */
  private String takeOutputUntilNextPrompt() throws InterruptedException {
    String completePrompt = ConsoleText.PROMPT + "\n";
    String output =
        process.awaitOutput(
            "its prompt",
            text -> text.indexOf(completePrompt, consumedOutputLength) >= 0);

    int promptStart = output.indexOf(completePrompt, consumedOutputLength);
    String operationOutput = output.substring(consumedOutputLength, promptStart);
    consumedOutputLength = promptStart + completePrompt.length();
    return operationOutput;
  }
}
