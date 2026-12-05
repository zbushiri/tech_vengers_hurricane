package com.model;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import location.DeviceLocationRequest;
import org.junit.Test;
import static org.junit.Assert.*;

public class DeviceLocationRequestTest {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5)).build();

    @Test public void servesConsentPageAndAcceptsOneSameOriginLocation() throws Exception {
        try (var request = new DeviceLocationRequest()) {
            URI page = request.page();
            assertEquals("127.0.0.1", page.getHost());
            var consent = HTTP.send(HttpRequest.newBuilder(page).GET().build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(200, consent.statusCode());
            assertTrue(consent.body().contains("Share my location"));
            assertEquals("no-store", consent.headers().firstValue("Cache-Control").orElseThrow());
            assertEquals(403, post(page, "https://example.invalid", "34,-81"));
            assertEquals(400, post(page, origin(page), "NaN,-81"));
            assertFalse(request.result().isDone());
            assertEquals(204, post(page, origin(page), "34.0,-81.0"));
            var result = request.result().get(5, TimeUnit.SECONDS);
            assertEquals(34.0, result.getLatitude(), 0);
            assertEquals(-81.0, result.getLongitude(), 0);
        }
    }

    @Test public void returnsAnActionableErrorWhenBrowserPermissionIsDenied() throws Exception {
        try (var request = new DeviceLocationRequest()) {
            URI page = request.page();
            assertEquals(204, post(page, origin(page), "denied"));
            var failure = assertThrows(ExecutionException.class, () -> request.result().get(5, TimeUnit.SECONDS));
            assertTrue(failure.getCause().getMessage().contains("permission was denied"));
        }
    }

    private static int post(URI page, String origin, String value) throws Exception {
        var request = HttpRequest.newBuilder(page).timeout(Duration.ofSeconds(5))
                .header("Origin", origin).POST(HttpRequest.BodyPublishers.ofString(value)).build();
        return HTTP.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    private static String origin(URI page) { return page.getScheme() + "://" + page.getRawAuthority(); }
}
