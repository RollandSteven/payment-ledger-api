package dev.rolland.ledger;
import jakarta.persistence.*;
import java.util.UUID;
@Entity
public class Account {
  @Id public UUID id = UUID.randomUUID(); public String name; public boolean allowNegative;
}
