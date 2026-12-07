package dev.rolland.ledger;
import jakarta.persistence.*;
import java.util.UUID;
/** One signed line of a transfer; a transfer always sums to zero. Money = long minor units. */
@Entity
public class LedgerEntry {
  @Id @GeneratedValue public Long id; public UUID transferId; public UUID accountId; public long amountMinor;
}
