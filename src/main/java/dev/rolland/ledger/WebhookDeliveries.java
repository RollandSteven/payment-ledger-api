package dev.rolland.ledger;
import java.time.Instant;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
public interface WebhookDeliveries extends JpaRepository<WebhookDelivery, UUID> {
  List<WebhookDelivery> findTop50ByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(String status, Instant now);
}
