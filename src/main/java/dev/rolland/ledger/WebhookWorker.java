package dev.rolland.ledger;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Polls due deliveries, POSTs them, retries with exponential backoff, gives up after max attempts. At-least-once delivery. */
@Component
public class WebhookWorker {
  private final WebhookDeliveries deliveries;
  private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
  @Value("${ledger.webhook.secret:dev-secret}") String secret;
  @Value("${ledger.webhook.base-delay-ms:1000}") long baseDelayMs;
  @Value("${ledger.webhook.max-attempts:6}") int maxAttempts;
  public WebhookWorker(WebhookDeliveries d) { deliveries = d; }

  @Scheduled(fixedDelayString = "${ledger.webhook.poll-ms:500}")
  public void run() {
    for (var d : deliveries.findTop50ByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc("PENDING", Instant.now())) attempt(d);
  }

  void attempt(WebhookDelivery d) {
    boolean ok = false; String err = null;
    try {
      var req = HttpRequest.newBuilder(URI.create(d.url)).timeout(Duration.ofSeconds(5))
          .header("Content-Type", "application/json")
          .header("X-Ledger-Event-Id", d.id.toString())      // consumers dedupe on this id
          .header("X-Ledger-Signature", sign(d.payload))     // HMAC-SHA256 of the body
          .POST(HttpRequest.BodyPublishers.ofString(d.payload)).build();
      int code = client.send(req, HttpResponse.BodyHandlers.discarding()).statusCode();
      ok = code >= 200 && code < 300;
      if (!ok) err = "HTTP " + code;
    } catch (Exception e) {
      if (e instanceof InterruptedException) Thread.currentThread().interrupt();
      err = e.getClass().getSimpleName() + ": " + e.getMessage();
    }
    d.attempts++;
    if (ok) d.status = "DELIVERED";
    else if (d.attempts >= maxAttempts) d.status = "FAILED";
    else d.nextAttemptAt = Instant.now().plusMillis(baseDelayMs * (1L << Math.min(d.attempts - 1, 10)));
    d.lastError = ok || err == null ? null : err.substring(0, Math.min(err.length(), 400));
    deliveries.save(d);
  }

  private String sign(String body) throws Exception {
    var mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
    return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
  }
}
