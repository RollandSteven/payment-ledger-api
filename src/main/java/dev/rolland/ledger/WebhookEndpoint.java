package dev.rolland.ledger;
import jakarta.persistence.*;
import java.util.UUID;
@Entity
public class WebhookEndpoint { @Id public UUID id = UUID.randomUUID(); public String url; }
