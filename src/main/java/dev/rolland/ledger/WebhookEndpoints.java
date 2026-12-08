package dev.rolland.ledger;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
public interface WebhookEndpoints extends JpaRepository<WebhookEndpoint, UUID> {}
