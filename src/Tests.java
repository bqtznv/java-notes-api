import com.sun.net.httpserver.HttpServer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

public class Tests {
    static int total = 0;
    static int passed = 0;

    static void check(String name, boolean condition) {
        total++;

        if (condition) {
            passed++;
            System.out.println("PASS: " + name);
        } else {
            System.out.println("FAIL: " + name);
        }
    }

    public static void main(String[] args) throws Exception {
        HttpServer server = Server.makeServer(0);
        server.start();

        try {
            int port = server.getAddress().getPort();
            String baseUrl = "http://127.0.0.1:" + port;
            HttpClient client = HttpClient.newHttpClient();

            HttpResponse<String> root = client.send(
                    HttpRequest.newBuilder(
                            URI.create(baseUrl + "/")
                    ).build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            check("root answers", root.statusCode() == 200);

            HttpResponse<String> health = client.send(
                    HttpRequest.newBuilder(
                            URI.create(baseUrl + "/healthz")
                    ).build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            check(
                    "healthz is okay",
                    health.statusCode() == 200 && !health.body().isBlank()
            );

            HttpResponse<String> notes = client.send(
                    HttpRequest.newBuilder(
                            URI.create(baseUrl + "/notes")
                    ).build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            check("notes count is three", notes.body().equals("3"));

            String before = client.send(HttpRequest.newBuilder(URI.create(baseUrl + "/metrics")).build(),
                    HttpResponse.BodyHandlers.ofString()).body();
            check("counter and histogram exposed", before.contains("# TYPE http_requests_total counter")
                    && before.contains("# TYPE http_request_duration_seconds histogram"));
            for (int i = 0; i < 30; i++) {
                client.send(HttpRequest.newBuilder(URI.create(baseUrl + "/healthz")).build(),
                        HttpResponse.BodyHandlers.discarding());
                client.send(HttpRequest.newBuilder(URI.create(baseUrl + "/unknown/" + i)).build(),
                        HttpResponse.BodyHandlers.discarding());
            }
            HttpResponse<String> metrics = client.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/metrics")).build(),
                    HttpResponse.BodyHandlers.ofString());
            check("metrics content type", metrics.statusCode() == 200
                    && metrics.headers().firstValue("Content-Type").orElse("").contains("text/plain"));
            check("traffic counted", metrics.body().contains("http_requests_total{method=\"GET\",route=\"/healthz\",code=\"200\",} 31.0"));
            check("histogram counts traffic", metrics.body().contains("http_request_duration_seconds_count{method=\"GET\",route=\"/healthz\",} 31.0"));
            check("unknown routes stay bounded", !metrics.body().contains("/unknown/")
                    && metrics.body().contains("route=\"unmatched\""));
        } finally {
            server.stop(0);
        }

        System.out.println("TESTS: " + passed + "/" + total);
        System.exit(passed == total ? 0 : 1);
    }
}
