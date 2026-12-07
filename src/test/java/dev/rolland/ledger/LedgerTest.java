package dev.rolland.ledger;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LedgerTest {
  @Autowired TestRestTemplate http;
  String acct(String n, boolean neg) { return (String) http.postForObject("/accounts", Map.of("name", n, "allowNegative", neg), Map.class).get("id"); }
  ResponseEntity<Map> xfer(String key, String f, String t, long amt) {
    var h = new HttpHeaders(); h.set("Idempotency-Key", key);
    return http.exchange("/transfers", HttpMethod.POST, new HttpEntity<>(Map.of("fromAccountId", f, "toAccountId", t, "amountMinor", amt), h), Map.class);
  }
  long bal(String id) { return ((Number) http.getForObject("/accounts/" + id + "/balance", Map.class).get("balanceMinor")).longValue(); }

  @Test void retryWithSameKeyMovesMoneyOnce() {
    String world = acct("world", true), a = acct("a", false);
    assertEquals(200, xfer("k1", world, a, 1000).getStatusCode().value());
    assertEquals(200, xfer("k1", world, a, 1000).getStatusCode().value());
    assertEquals(1000, bal(a));
    assertEquals(422, xfer("k1", world, a, 999).getStatusCode().value());
    assertEquals(true, http.getForObject("/reconciliation", Map.class).get("ok"));
  }
  @Test void cannotOverdraw() {
    String world = acct("w2", true), a = acct("a2", false), b = acct("b2", false);
    xfer("d1", world, a, 500);
    assertEquals(409, xfer("d2", a, b, 501).getStatusCode().value());
    assertEquals(500, bal(a));
  }
}
