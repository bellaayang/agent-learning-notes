package agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Runs the loop against a local fake API, so no key or money is needed. */
class AgentLoopTest {

    private static final String TOOL_USE = reply("tool_use",
            "{\"type\":\"tool_use\",\"id\":\"toolu_1\",\"name\":\"calculator\","
            + "\"input\":{\"left\":1,\"right\":2,\"operation\":\"ADD\"}}");
    private static final String DONE = reply("end_turn", "{\"type\":\"text\",\"text\":\"3\"}");
    private static final Duration AMPLE = Duration.ofSeconds(30);

    private final AtomicInteger requests = new AtomicInteger();
    private HttpServer server;

    private static String reply(String stopReason, String block) {
        return "{\"id\":\"msg\",\"type\":\"message\",\"role\":\"assistant\",\"model\":\"fake\","
                + "\"content\":[" + block + "],\"stop_reason\":\"" + stopReason + "\","
                + "\"stop_sequence\":null,\"usage\":{\"input_tokens\":1,\"output_tokens\":1}}";
    }

    /** The n-th request gets the n-th body; the last body repeats. */
    private AnthropicClient serve(int status, long delayMillis, String... bodies) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            int index = Math.min(requests.getAndIncrement(), bodies.length - 1);
            exchange.getRequestBody().readAllBytes();
            try {
                Thread.sleep(delayMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] body = bodies[index].getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("content-type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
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
    void returnsAnswerAfterUsingTool() throws IOException {
        AnthropicClient client = serve(200, 0, TOOL_USE, DONE);
        assertEquals("3", AgentLoop.run(client, "1+2", AMPLE));
        assertEquals(2, requests.get());
    }

    @Test
    void stopsAtMaxSteps() throws IOException {
        AnthropicClient client = serve(200, 0, TOOL_USE);
        assertThrows(IllegalStateException.class, () -> AgentLoop.run(client, "q", AMPLE));
        assertEquals(10, requests.get());
    }

    @Test
    void rejectsTruncatedReply() throws IOException {
        AnthropicClient client = serve(200, 0, reply("max_tokens", "{\"type\":\"text\",\"text\":\"half\"}"));
        assertThrows(IllegalStateException.class, () -> AgentLoop.run(client, "q", AMPLE));
    }

    @Test
    void timesOutOnSlowRequest() throws IOException {
        AnthropicClient client = serve(200, 2_000, DONE);
        assertThrows(AnthropicIoException.class,
                () -> AgentLoop.run(client, "q", Duration.ofMillis(300)));
    }

    @Test
    void explainsAuthenticationError() throws IOException {
        AnthropicClient client = serve(401, 0,
                "{\"type\":\"error\",\"error\":{\"type\":\"authentication_error\",\"message\":\"bad key\"}}");
        AnthropicServiceException error = assertThrows(AnthropicServiceException.class,
                () -> AgentLoop.run(client, "q", AMPLE));
        assertTrue(AgentLoop.describe(error).contains("ANTHROPIC_API_KEY"));
    }
}
