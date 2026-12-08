package dev.rolland.ledger;
import static org.junit.jupiter.api.Assertions.*;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;

/** The receiver fails twice with HTTP 500, then succeeds. The same event must be retried until delivered. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"spring.datasource.url=jdbc:h2:mem:webhooktest", "ledger.webhook.base-delay-ms=100", "ledger.webhook.poll-ms=100"})
class WebhookTest {
  @Autowired TestRestTemplate http;
  String acct(String n, boolean neg) { return (String) http.postForObject("/accounts", Map.of("name", n, "allowNegative", neg), Map.class).get("id"); }

  @Test void failedDeliveriesAreRetriedWithTheSameEventId() throws Exception {
    var calls = new AtomicInteger(); List<String> ids = new CopyOnWriteArrayList<>(); List<String> sigs = new CopyOnWriteArrayList<>();
    HttpServer srv = HttpServer.create(new InetSocketAddress(0), 0);
    srv.createContext("/hook", ex -> {
      ids.add(ex.getRequestHeaders().getFirst("X-Ledger-Event-Id")); sigs.add(ex.getRequestHeaders().getFirst("X-Ledger-Signature"));
      ex.getRequestBody().readAllBytes();
      ex.sendResponseHeaders(calls.incrementAndGet() <= 2 ? 500 : 200, -1); ex.close();
    });
    srv.start();
    try {
      http.postForObject("/webhooks", Map.of("url", "http://localhost:" + srv.getAddress().getPort() + "/hook"), Map.class);
      String w = acct("ww", true), a = acct("wa", false);
      var h = new HttpHeaders(); h.set("Idempotency-Key", "wh-1");
      http.exchange("/transfers", HttpMethod.POST, new HttpEntity<>(Map.of("fromAccountId", w, "toAccountId", a, "amountMinor", 700), h), Map.class);

      String status = "";
      long deadline = System.currentTimeMillis() + 15000;
      while (!"DELIVERED".equals(status) && System.currentTimeMillis() < deadline) {
        Thread.sleep(100);
        List<Map<String, Object>> ds = http.getForObject("/webhooks/deliveries", List.class);
        if (!ds.isEmpty()) status = (String) ds.get(0).get("status");
      }
      assertEquals("DELIVERED", status);
      assertEquals(3, calls.get());                       // 2 failures + 1 success
      assertEquals(1, new HashSet<>(ids).size());         // same event id every time, so consumers can dedupe
      assertTrue(sigs.stream().allMatch(s -> s != null && s.length() == 64)); // HMAC-SHA256 hex
    } finally { srv.stop(0); }
  }
}
