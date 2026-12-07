package dev.rolland.ledger;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
public interface Transfers extends JpaRepository<Transfer, UUID> { Optional<Transfer> findByIdempotencyKey(String k); }
