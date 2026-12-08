package dev.rolland.ledger;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
/** Outbox row: written in the same DB transaction as the transfer, so an event is never lost or sent for a rolled-back transfer. */
@Entity
public class WebhookDelivery {
  @Id public UUID id = UUID.randomUUID(); public UUID transferId; public String url;
  @Column(length = 2000) public String payload;
  public String status = "PENDING"; // PENDING -> DELIVERED or FAILED
  public int attempts; public Instant nextAttemptAt = Instant.now();
  @Column(length = 500) public String lastError;
}
