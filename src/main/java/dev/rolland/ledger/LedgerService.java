package dev.rolland.ledger;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
@Service
public class LedgerService {
  private final Accounts accounts; private final Entries entries; private final Transfers transfers;
  public LedgerService(Accounts a, Entries e, Transfers t) { accounts = a; entries = e; transfers = t; }

  @Transactional
  public Transfer transfer(String key, UUID from, UUID to, long amount) {
    if (amount <= 0 || from.equals(to)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "amount must be > 0 and accounts must differ");
    String hash = from + "|" + to + "|" + amount;
    var existing = transfers.findByIdempotencyKey(key);
    if (existing.isPresent()) { // same key + same request = replay; same key + different request = client bug
      if (existing.get().requestHash.equals(hash)) return existing.get();
      throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Idempotency-Key reused with a different request");
    }
    var locked = accounts.lockAll(List.of(from, to));
    if (locked.size() != 2) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "account not found");
    var source = locked.stream().filter(a -> a.id.equals(from)).findFirst().get();
    if (!source.allowNegative && entries.balance(from) < amount) throw new ResponseStatusException(HttpStatus.CONFLICT, "insufficient funds");
    var t = new Transfer(); t.idempotencyKey = key; t.requestHash = hash; t.fromId = from; t.toId = to; t.amountMinor = amount;
    transfers.save(t);
    entries.save(entry(t.id, from, -amount));
    entries.save(entry(t.id, to, amount));
    return t;
  }
  private LedgerEntry entry(UUID tid, UUID acc, long amt) { var e = new LedgerEntry(); e.transferId = tid; e.accountId = acc; e.amountMinor = amt; return e; }

  public Map<String, Object> reconcile() {
    var bad = entries.unbalanced();
    return Map.of("ok", bad.isEmpty() && entries.total() == 0, "ledgerTotalMinor", entries.total(), "unbalancedTransfers", bad);
  }
  public long balance(UUID id) {
    if (!accounts.existsById(id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "account not found");
    return entries.balance(id);
  }
}
