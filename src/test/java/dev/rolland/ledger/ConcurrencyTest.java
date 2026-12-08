package dev.rolland.ledger;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;

/** 20 clients fire the same request with the same Idempotency-Key at once; money must move exactly once. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ConcurrencyTest {
  @Autowired TestRestTemplate http;
  String acct(String n, boolean neg) { return (String) http.postForObject("/accounts", Map.of("name", n, "allowNegative", neg), Map.class).get("id"); }

  @Test void parallelRetriesWithSameKeyMoveMoneyOnce() throws Exception {
    String world = acct("cw", true), a = acct("ca", false);
    var h = new HttpHeaders(); h.set("Idempotency-Key", "race-1");
    var req = new HttpEntity<>(Map.of("fromAccountId", world, "toAccountId", a, "amountMinor", 1000), h);
    var pool = Executors.newFixedThreadPool(20);
    List<Future<Integer>> results = new ArrayList<>();
    for (int i = 0; i < 20; i++) results.add(pool.submit(() -> {
      int status = 0;
      for (int attempt = 0; attempt < 5 && status != 200; attempt++) // a 409 means "retry", exactly as a real client would
        status = http.exchange("/transfers", HttpMethod.POST, req, Map.class).getStatusCode().value();
      return status;
    }));
    for (var f : results) assertEquals(200, f.get(30, TimeUnit.SECONDS));
    pool.shutdown();
    long bal = ((Number) http.getForObject("/accounts/" + a + "/balance", Map.class).get("balanceMinor")).longValue();
    assertEquals(1000, bal);
    assertEquals(true, http.getForObject("/reconciliation", Map.class).get("ok"));
  }
}
