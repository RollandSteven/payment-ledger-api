package dev.rolland.ledger;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = "idempotencyKey"))
public class Transfer {
  @Id public UUID id = UUID.randomUUID(); public String idempotencyKey; public String requestHash;
  public UUID fromId; public UUID toId; public long amountMinor; public Instant createdAt = Instant.now();
}
