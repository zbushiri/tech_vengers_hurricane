package location;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Receives a one-time, browser-approved location over a loopback connection. */
public final class DeviceLocationRequest implements AutoCloseable {
    private static final int MAX_RESULT_BYTES = 96;
    private static final String CSP = "default-src 'none'; script-src 'self'; style-src 'unsafe-inline'; "
            + "connect-src 'self'; base-uri 'none'; frame-ancestors 'none'; form-action 'none'";

    private final HttpServer server;
    private final URI page;
    private final CompletableFuture<Coordinates> result = new CompletableFuture<>();

    public DeviceLocationRequest() throws IOException {
        String path = "/" + UUID.randomUUID() + "/";
        byte[] html = resource("device-location.html");
        byte[] script = resource("device-location.js");
        server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        page = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path);
        server.createContext(path, exchange -> handle(exchange, html, script));
        result.orTimeout(90, TimeUnit.SECONDS).whenComplete((coordinates, failure) -> server.stop(0));
        server.start();
    }

    public URI page() { return page; }

    public CompletableFuture<Coordinates> result() { return result.copy(); }

    private void handle(HttpExchange exchange, byte[] html, byte[] script) throws IOException {
        try (exchange) {
            String path = exchange.getRequestURI().getRawPath();
            String method = exchange.getRequestMethod();
            if (!page.getRawAuthority().equals(exchange.getRequestHeaders().getFirst("Host"))) {
                exchange.sendResponseHeaders(403, -1);
                return;
            }
            if ("GET".equals(method) && page.getRawPath().equals(path)) {
                respond(exchange, "text/html; charset=utf-8", html);
            } else if ("GET".equals(method) && (page.getRawPath() + "device-location.js").equals(path)) {
                respond(exchange, "text/javascript; charset=utf-8", script);
            } else if ("POST".equals(method) && page.getRawPath().equals(path)) {
                receiveLocation(exchange);
            } else {
                exchange.sendResponseHeaders(404, -1);
            }
        }
    }

    private void receiveLocation(HttpExchange exchange) throws IOException {
        String origin = page.getScheme() + "://" + page.getRawAuthority();
        if (!origin.equals(exchange.getRequestHeaders().getFirst("Origin"))) {
            exchange.sendResponseHeaders(403, -1);
            return;
        }
        byte[] bytes = exchange.getRequestBody().readNBytes(MAX_RESULT_BYTES + 1);
        if (bytes.length > MAX_RESULT_BYTES) {
            exchange.sendResponseHeaders(413, -1);
            return;
        }
        String body = new String(bytes, StandardCharsets.UTF_8);
        Coordinates coordinates = null;
        IOException failure = null;
        try {
            switch (body) {
                case "denied" -> failure = new IOException("Location permission was denied. Allow location in your browser and try again.");
                case "unavailable" -> failure = new IOException("Your browser could not find your location. Check device location settings or use your saved address.");
                case "timeout" -> failure = new IOException("The browser timed out finding your location. Try again or use your saved address.");
                default -> coordinates = parse(body);
            }
        } catch (IllegalArgumentException invalid) {
            exchange.sendResponseHeaders(400, -1);
            return;
        }
        exchange.sendResponseHeaders(204, -1);
        exchange.close();
        if (failure == null) result.complete(coordinates);
        else result.completeExceptionally(failure);
    }

    private static Coordinates parse(String body) {
        String[] fields = body.split(",", -1);
        if (fields.length != 2) throw new IllegalArgumentException("Expected latitude and longitude.");
        double latitude = Double.parseDouble(fields[0]);
        double longitude = Double.parseDouble(fields[1]);
        if (!Double.isFinite(latitude) || !Double.isFinite(longitude)
                || Math.abs(latitude) > 90 || Math.abs(longitude) > 180) {
            throw new IllegalArgumentException("Location coordinates are out of range.");
        }
        return new Coordinates(latitude, longitude);
    }

    private static void respond(HttpExchange exchange, String contentType, byte[] body) throws IOException {
        var headers = exchange.getResponseHeaders();
        headers.set("Content-Type", contentType);
        headers.set("Cache-Control", "no-store");
        headers.set("Content-Security-Policy", CSP);
        headers.set("Permissions-Policy", "geolocation=(self)");
        headers.set("Referrer-Policy", "no-referrer");
        headers.set("X-Content-Type-Options", "nosniff");
        exchange.sendResponseHeaders(200, body.length);
        exchange.getResponseBody().write(body);
    }

    private static byte[] resource(String name) throws IOException {
        try (var stream = DeviceLocationRequest.class.getResourceAsStream(name)) {
            if (stream == null) throw new IOException("Location page is missing.");
            return stream.readAllBytes();
        }
    }

    @Override
    public void close() { result.cancel(false); }
}
