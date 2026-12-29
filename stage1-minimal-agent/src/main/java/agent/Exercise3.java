package agent;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.models.beta.messages.BetaContentBlock;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.BetaToolUseBlock;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.anthropic.models.messages.Model;
import java.util.List;

/** Exercise 3: register Calculator and observe what the model returns. No tool is executed. */
public final class Exercise3 {

    private static final long MAX_TOKENS = 1024L;
    private static final List<String> QUESTIONS = List.of("What is 123456 × 789012?", "Hello");

    private Exercise3() {}

    public static void main(String[] args) {
        AnthropicClient client = createClient();
        for (String question : QUESTIONS) {
            ask(client, question);
        }
    }

    private static AnthropicClient createClient() {
        AnthropicOkHttpClient.Builder builder = AnthropicOkHttpClient.builder().fromEnv();
        String baseUrl = System.getenv("ANTHROPIC_BASE_URL");
        if (baseUrl != null && !baseUrl.isBlank()) {
            builder.baseUrl(baseUrl.trim());
        }
        return builder.build();
    }

    private static void ask(AnthropicClient client, String question) {
        MessageCreateParams params = MessageCreateParams.builder()
                .model(System.getenv().getOrDefault("ANTHROPIC_MODEL", Model.CLAUDE_SONNET_5_5.asString()))
                .maxTokens(MAX_TOKENS)
                .addTool(Calculator.class)
                .addUserMessage(question)
                .build();

        BetaMessage message = client.beta().messages().create(params);

        System.out.println("\nQuestion: " + question);
        System.out.println("stop_reason: "
                + message.stopReason().map(Object::toString).orElse("(none)"));
        for (BetaContentBlock block : message.content()) {
            printBlock(block);
        }
    }

    private static void printBlock(BetaContentBlock block) {
        if (block.isText()) {
            System.out.println("[text] " + block.asText().text());
        } else if (block.isToolUse()) {
            BetaToolUseBlock toolUse = block.asToolUse();
            System.out.println("[tool_use]");
            System.out.println("  id: " + toolUse.id());
            System.out.println("  name: " + toolUse.name());
            System.out.println("  input: " + toolUse._input());
        } else {
            System.out.println("[other] " + block);
        }
    }
}
