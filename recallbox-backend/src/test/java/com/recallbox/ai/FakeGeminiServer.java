package com.recallbox.ai;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;

/** Minimal in-process stand-in for the Gemini REST API so provider code can be tested without network access or an API key. */
final class FakeGeminiServer implements AutoCloseable {

    record Reply(int status, String body) { }

    record Recorded(String path, String apiKey, String body) { }

    private final HttpServer server;
    private final ConcurrentLinkedQueue<Reply> replies = new ConcurrentLinkedQueue<>();
    private final List<Recorded> requests = new CopyOnWriteArrayList<>();
    private volatile Reply last = new Reply(200, "{}");

    FakeGeminiServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            requests.add(new Recorded(exchange.getRequestURI().getPath(), exchange.getRequestHeaders().getFirst("x-goog-api-key"), body));
            Reply r = replies.poll();
            if (r == null) r = last;
            last = r;
            byte[] out = r.body().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(r.status(), out.length);
            exchange.getResponseBody().write(out);
            exchange.close();
        });
        server.start();
    }

    FakeGeminiServer reply(int status, String body) { replies.add(new Reply(status, body)); return this; }

    String baseUrl() { return "http://127.0.0.1:" + server.getAddress().getPort() + "/v1beta"; }

    List<Recorded> requests() { return requests; }

    @Override public void close() { server.stop(0); }
}
