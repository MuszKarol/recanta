package io.github.muszkarol.recanta.revocations.adapter.http;

import io.github.muszkarol.recanta.revocations.application.FeedPorts;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

/** Posts webhooks without following redirects, so an endpoint cannot bounce revocations to another host. */
public class HttpWebhookTransport implements FeedPorts.WebhookTransport {

    private static final String USER_AGENT = "Recanta-Webhooks/1";

    private final HttpClient http;
    private final Duration timeout;

    public HttpWebhookTransport(Duration timeout) {
        this.http = HttpClient.newBuilder().connectTimeout(timeout).followRedirects(HttpClient.Redirect.NEVER)
                .build();
        this.timeout = timeout;
    }

    @Override
    public Response post(URI url, Map<String, String> headers, String body) {
        HttpRequest.Builder request = HttpRequest.newBuilder(url).timeout(timeout)
                .header("Content-Type", "application/json").header("User-Agent", USER_AGENT)
                .POST(HttpRequest.BodyPublishers.ofString(body));
        headers.forEach(request::header);
        try {
            HttpResponse<Void> response = http.send(request.build(), HttpResponse.BodyHandlers.discarding());
            return new Response(response.statusCode(), null);
        } catch (IOException e) {
            return new Response(null, e.getClass().getSimpleName() + ": " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Response(null, "Interrupted");
        }
    }
}
