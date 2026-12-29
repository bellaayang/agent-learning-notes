package agent;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.models.beta.messages.BetaContentBlock;
import com.anthropic.models.beta.messages.BetaContentBlockParam;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.anthropic.models.messages.Model;
import java.util.List;

/** Part 3: one full round trip (ask, execute the tool, send the result back). */
public final class ToolRoundTrip {

    private static final long MAX_TOKENS = 1024L;
    private static final String QUESTION = "What is 123456 × 789012?";

    private ToolRoundTrip() {}

    public static void main(String[] args) {
        AnthropicClient client = createClient();

        MessageCreateParams firstRequest = MessageCreateParams.builder()
                .model(System.getenv().getOrDefault("ANTHROPIC_MODEL", Model.CLAUDE_SONNET_5_5.asString()))
                .maxTokens(MAX_TOKENS)
                .addTool(Calculator.class)
                .addUserMessage(QUESTION)
                .build();
        BetaMessage first = client.beta().messages().create(firstRequest);
        print("First response", first);

        // One reply may hold several tool_use blocks; every one needs a result.
        List<BetaContentBlockParam> results = first.content().stream()
                .flatMap(block -> block.toolUse().stream())
                .map(ToolExecutor::run)
                .toList();
        if (results.isEmpty()) {
            return;
        }

        // History is now: user question, assistant reply (unchanged), user tool_result.
        MessageCreateParams secondRequest = firstRequest.toBuilder()
                .addMessage(first)
                .addUserMessageOfContentBlockParams(results)
                .build();
        print("Second response", client.beta().messages().create(secondRequest));
    }

    private static AnthropicClient createClient() {
        AnthropicOkHttpClient.Builder builder = AnthropicOkHttpClient.builder().fromEnv();
        String baseUrl = System.getenv("ANTHROPIC_BASE_URL");
        if (baseUrl != null && !baseUrl.isBlank()) {
            builder.baseUrl(baseUrl.trim());
        }
        return builder.build();
    }

    private static void print(String title, BetaMessage message) {
        System.out.println("\n== " + title);
        System.out.println("stop_reason: "
                + message.stopReason().map(Object::toString).orElse("(none)"));
        for (BetaContentBlock block : message.content()) {
            block.text().ifPresent(text -> System.out.println("[text] " + text.text()));
            block.toolUse().ifPresent(toolUse ->
                    System.out.println("[tool_use] " + toolUse.name() + " " + toolUse._input()));
        }
    }
}
