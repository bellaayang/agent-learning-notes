package agent;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.Model;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.StructuredMessage;
import com.anthropic.models.messages.StructuredMessageCreateParams;
import java.time.LocalDate;

/** Structured output: one request turns a sentence into a Meeting object. */
public final class MeetingExtractor {

    private static final long MAX_TOKENS = 1024L;
    private static final String DEFAULT_SENTENCE = "Meet Xiao Wang tomorrow at 3 pm.";

    private MeetingExtractor() {}

    public static void main(String[] args) {
        String sentence = args.length > 0 ? String.join(" ", args) : DEFAULT_SENTENCE;
        AnthropicClient client = AnthropicOkHttpClient.fromEnv();

        Meeting meeting = extract(client, sentence, LocalDate.now());

        System.out.println("Input:  " + sentence);
        System.out.println("date:   " + meeting.date.orElse(null));
        System.out.println("time:   " + meeting.time.orElse(null));
        System.out.println("people: " + meeting.people);
        System.out.println("event:  " + meeting.event);
    }

    static Meeting extract(AnthropicClient client, String sentence, LocalDate today) {
        StructuredMessageCreateParams<Meeting> params = MessageCreateParams.builder()
                .model(System.getenv().getOrDefault("ANTHROPIC_MODEL", Model.CLAUDE_SONNET_5_5.asString()))
                .maxTokens(MAX_TOKENS)
                // The model does not know the date, so relative words need it.
                .system("Extract the meeting from the user's sentence. Today is "
                        + today + " (" + today.getDayOfWeek() + ").")
                .outputConfig(Meeting.class)
                .addUserMessage(sentence)
                .build();

        StructuredMessage<Meeting> response = client.messages().create(params);

        // A truncated or refused reply does not have to match the schema.
        StopReason reason = response.stopReason().orElse(null);
        if (!StopReason.END_TURN.equals(reason)) {
            throw new IllegalStateException("no structured result, stop_reason: " + reason);
        }
        return response.content().stream()
                .flatMap(block -> block.text().stream())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("response has no text block"))
                .text();
    }
}
