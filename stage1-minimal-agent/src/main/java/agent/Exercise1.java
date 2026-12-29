package agent;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.models.messages.ContentBlock;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.Model;

/** Exercise 1: send one plain request, print reply text and stop reason. */
public final class Exercise1 {

    private static final long MAX_TOKENS = 1024L;

    private Exercise1() {}

    public static void main(String[] args) {
        // Reads ANTHROPIC_API_KEY from the environment; throws if it is missing.
        AnthropicOkHttpClient.Builder builder = AnthropicOkHttpClient.builder().fromEnv();

        // Set ANTHROPIC_BASE_URL explicitly when using a relay service.
        String baseUrl = System.getenv("ANTHROPIC_BASE_URL");
        if (baseUrl != null && !baseUrl.isBlank()) {
            builder.baseUrl(baseUrl.trim());
        }
        System.out.println("base_url: " + (baseUrl == null || baseUrl.isBlank() ? "(official default)" : baseUrl.trim()));

        AnthropicClient client = builder.build();

        MessageCreateParams params = MessageCreateParams.builder()
                .model(System.getenv().getOrDefault("ANTHROPIC_MODEL", Model.CLAUDE_SONNET_5_5.asString()))
                .maxTokens(MAX_TOKENS)
                .addUserMessage("Explain what an agent loop is in one sentence.")
                .build();

        Message message = client.messages().create(params);

        // content() is a list of blocks; keep only the text ones.
        for (ContentBlock block : message.content()) {
            block.text().ifPresent(textBlock -> System.out.println("Reply: " + textBlock.text()));
        }

        // stopReason() is Optional: the field may be absent in a response.
        System.out.println("stop_reason: "
                + message.stopReason().map(Object::toString).orElse("(none)"));
    }
}
