import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.prometheus.client.CollectorRegistry;
import io.prometheus.client.Counter;
import io.prometheus.client.Histogram;
import io.prometheus.client.exporter.common.TextFormat;

import java.io.IOException;
import java.io.OutputStream;
import java.io.StringWriter;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

public class Server {
    static final List<String> NOTES = List.of("alpha", "beta", "gamma");

    public static HttpServer makeServer(int port) throws IOException {
        String greeting = System.getenv().getOrDefault("GREETING", "hello");
        CollectorRegistry registry = new CollectorRegistry();
        Counter requests = Counter.build("http_requests_total", "Requests served by method, route and status.")
                .labelNames("method", "route", "code").register(registry);
        Histogram duration = Histogram.build("http_request_duration_seconds", "Request duration in seconds.")
                .labelNames("method", "route")
                .buckets(.005, .01, .025, .05, .1, .25, .5, 1, 2.5, 5).register(registry);
        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        server.createContext("/", exchange -> {
            long start = System.nanoTime();
            // Labels use exact route names, never raw URLs or query strings.
            String path = exchange.getRequestURI().getPath();
            String route = List.of("/", "/healthz", "/notes", "/metrics").contains(path)
                    ? path : "unmatched";
            String method = List.of("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS")
                    .contains(exchange.getRequestMethod()) ? exchange.getRequestMethod() : "OTHER";
            try {
                if (!method.equals("GET")) {
                    send(exchange, 405, "method not allowed", "text/plain; charset=utf-8");
                } else if (route.equals("/metrics")) {
                    StringWriter text = new StringWriter();
                    TextFormat.write004(text, registry.metricFamilySamples());
                    send(exchange, 200, text.toString(), TextFormat.CONTENT_TYPE_004);
                } else if (route.equals("/healthz")) {
                    send(exchange, 200, "ok", "text/plain; charset=utf-8");
                } else if (route.equals("/notes")) {
                    send(exchange, 200, String.valueOf(NOTES.size()), "text/plain; charset=utf-8");
                } else if (route.equals("/")) {
                    send(exchange, 200, greeting + " from notes service", "text/plain; charset=utf-8");
                } else {
                    send(exchange, 404, "not found", "text/plain; charset=utf-8");
                }
            } finally {
                double seconds = (System.nanoTime() - start) / 1e9;
                int code = exchange.getResponseCode() < 0 ? 500 : exchange.getResponseCode();
                requests.labels(method, route, Integer.toString(code)).inc();
                duration.labels(method, route).observe(seconds);
                System.out.printf(Locale.ROOT,
                        "{\"method\":\"%s\",\"route\":\"%s\",\"code\":%d,\"duration_s\":%.9f}%n",
                        method, route, code, seconds);
                exchange.close();
            }
        });
        return server;
    }

    private static void send(HttpExchange exchange, int status, String body, String contentType)
            throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        makeServer(port).start();
    }
}
