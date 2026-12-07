package dev.rolland.ledger;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
public interface Accounts extends JpaRepository<Account, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE) // lock in id order to avoid deadlocks
  @Query("select a from Account a where a.id in :ids order by a.id") List<Account> lockAll(@Param("ids") Collection<UUID> ids);
}
