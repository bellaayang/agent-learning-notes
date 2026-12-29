package agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class MeetingExtractorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 28);

    private final AtomicReference<String> sent = new AtomicReference<>();
    private HttpServer server;

    private AnthropicClient serve(String stopReason, String text) throws IOException {
        String reply = "{\"id\":\"msg\",\"type\":\"message\",\"role\":\"assistant\",\"model\":\"fake\","
                + "\"content\":[{\"type\":\"text\",\"text\":\"" + text.replace("\"", "\\\"") + "\"}],"
                + "\"stop_reason\":\"" + stopReason + "\",\"stop_sequence\":null,"
                + "\"usage\":{\"input_tokens\":1,\"output_tokens\":1}}";
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            sent.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] body = reply.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("content-type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        return AnthropicOkHttpClient.builder()
                .apiKey("fake")
                .baseUrl("http://127.0.0.1:" + server.getAddress().getPort())
                .maxRetries(0)
                .build();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void parsesJsonIntoMeetingAndSendsToday() throws IOException {
        AnthropicClient client = serve("end_turn",
                "{\"date\":\"2026-12-29\",\"time\":null,\"people\":[\"Xiao Wang\"],\"event\":\"meeting\"}");

        Meeting meeting = MeetingExtractor.extract(client, "q", TODAY);

        assertEquals("2026-12-29", meeting.date.orElseThrow());
        assertTrue(meeting.time.isEmpty());
        assertEquals(List.of("Xiao Wang"), meeting.people);
        assertTrue(sent.get().contains("2026-12-28"));
        System.out.println("request: " + sent.get());
    }

    @Test
    void rejectsTruncatedReply() throws IOException {
        AnthropicClient client = serve("max_tokens", "{\"date\":");
        assertThrows(IllegalStateException.class,
                () -> MeetingExtractor.extract(client, "q", TODAY));
    }
}
