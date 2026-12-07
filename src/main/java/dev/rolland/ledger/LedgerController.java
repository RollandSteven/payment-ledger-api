package dev.rolland.ledger;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
@RestController
public class LedgerController {
  record NewAccount(@NotBlank String name, boolean allowNegative) {}
  record NewTransfer(@NotNull UUID fromAccountId, @NotNull UUID toAccountId, @Positive long amountMinor) {}
  private final LedgerService svc; private final Accounts accounts;
  public LedgerController(LedgerService s, Accounts a) { svc = s; accounts = a; }

  @PostMapping("/accounts") @ResponseStatus(HttpStatus.CREATED)
  Account create(@RequestBody @jakarta.validation.Valid NewAccount r) { var a = new Account(); a.name = r.name(); a.allowNegative = r.allowNegative(); return accounts.save(a); }

  @GetMapping("/accounts/{id}/balance")
  Map<String, Object> balance(@PathVariable UUID id) { return Map.of("accountId", id, "balanceMinor", svc.balance(id)); }

  @PostMapping("/transfers")
  Transfer transfer(@RequestHeader("Idempotency-Key") String key, @RequestBody @jakarta.validation.Valid NewTransfer r) {
    return svc.transfer(key, r.fromAccountId(), r.toAccountId(), r.amountMinor());
  }
  @GetMapping("/reconciliation") Map<String, Object> reconcile() { return svc.reconcile(); }

  @ExceptionHandler(DataIntegrityViolationException.class) // two requests raced on the same key; retrying replays the result
  ResponseEntity<Map<String, String>> race() { return ResponseEntity.status(409).body(Map.of("error", "concurrent request with same Idempotency-Key, retry")); }
}
