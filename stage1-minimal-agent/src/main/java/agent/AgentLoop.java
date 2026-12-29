package agent;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.RequestOptions;
import com.anthropic.errors.AnthropicException;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.models.beta.messages.BetaContentBlockParam;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.anthropic.models.messages.Model;
import java.time.Duration;
import java.util.List;
import java.util.stream.Collectors;

/** Part 4: repeat "ask, execute tools, send results" until the model is done. */
public final class AgentLoop {

    private static final long MAX_TOKENS = 1024L;
    private static final int MAX_STEPS = 10;
    private static final int MAX_RETRIES = 1;
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(60);
    private static final Duration TOTAL_TIMEOUT = Duration.ofMinutes(3);
    private static final String DEFAULT_QUESTION = "What is (123456 × 789012) + 999?";

    private AgentLoop() {}

    public static void main(String[] args) {
        String question = args.length > 0 ? String.join(" ", args) : DEFAULT_QUESTION;
        System.out.println("Question: " + question);
        try {
            System.out.println("Answer: " + run(createClient(), question, TOTAL_TIMEOUT));
        } catch (AnthropicException | IllegalStateException e) {
            System.err.println("Failed: " + describe(e));
            System.exit(1);
        }
    }

    /** Turns an exception into a short message that says what to check. */
    static String describe(RuntimeException e) {
        if (e instanceof AnthropicServiceException service) {
            String hint = switch (service.statusCode()) {
                case 401 -> "check ANTHROPIC_API_KEY";
                case 429 -> "rate or quota limit, try again later";
                default -> service.statusCode() >= 500 ? "server error, try again later" : "check the request and the model name";
            };
            return "API returned " + service.statusCode() + " (" + hint + "): " + e.getMessage();
        }
        if (e instanceof AnthropicIoException) {
            return "network error or request timeout: " + e.getMessage();
        }
        return e.getMessage();
    }

    /** One step is one request to the model. Returns the final answer text. */
    static String run(AnthropicClient client, String question, Duration totalTimeout) {
        long deadline = System.nanoTime() + totalTimeout.toNanos();
        MessageCreateParams request = MessageCreateParams.builder()
                .model(System.getenv().getOrDefault("ANTHROPIC_MODEL", Model.CLAUDE_SONNET_5_5.asString()))
                .maxTokens(MAX_TOKENS)
                .addTool(Calculator.class)
                .addTool(ReadFile.class)
                .addTool(SearchFiles.class)
                .addUserMessage(question)
                .build();

        for (int step = 1; step <= MAX_STEPS; step++) {
            Duration remaining = Duration.ofNanos(deadline - System.nanoTime());
            if (remaining.isNegative() || remaining.isZero()) {
                throw new IllegalStateException("exceeded the total time limit of " + totalTimeout.toSeconds() + " seconds");
            }
            // A request never gets more time than what is left for the whole run.
            RequestOptions options = RequestOptions.builder()
                    .timeout(remaining.compareTo(REQUEST_TIMEOUT) < 0 ? remaining : REQUEST_TIMEOUT)
                    .build();
            BetaMessage response = client.beta().messages().create(request, options);
            BetaStopReason reason = response.stopReason().orElse(null);
            System.out.println("Step " + step + ", stop_reason: " + reason);

            if (BetaStopReason.END_TURN.equals(reason)) {
                return textOf(response);
            }
            // Anything else (max_tokens, refusal, ...) must not pass as success.
            if (!BetaStopReason.TOOL_USE.equals(reason)) {
                throw new IllegalStateException("agent stopped unexpectedly, stop_reason: " + reason);
            }
            request = request.toBuilder()
                    .addMessage(response)
                    .addUserMessageOfContentBlockParams(executeTools(response))
                    .build();
        }
        throw new IllegalStateException("exceeded max steps: " + MAX_STEPS);
    }

    private static List<BetaContentBlockParam> executeTools(BetaMessage response) {
        return response.content().stream()
                .flatMap(block -> block.toolUse().stream())
                .peek(toolUse -> System.out.println("  Calling " + toolUse.name() + " " + toolUse._input()))
                .map(ToolExecutor::run)
                .toList();
    }

    private static String textOf(BetaMessage response) {
        return response.content().stream()
                .flatMap(block -> block.text().stream())
                .map(text -> text.text())
                .collect(Collectors.joining("\n"));
    }

    private static AnthropicClient createClient() {
        AnthropicOkHttpClient.Builder builder = AnthropicOkHttpClient.builder()
                .fromEnv()
                // The SDK retries connection errors, 429 and 5xx by itself.
                .maxRetries(MAX_RETRIES);
        String baseUrl = System.getenv("ANTHROPIC_BASE_URL");
        if (baseUrl != null && !baseUrl.isBlank()) {
            builder.baseUrl(baseUrl.trim());
        }
        return builder.build();
    }
}
