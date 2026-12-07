package dev.rolland.ledger;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
public interface Entries extends JpaRepository<LedgerEntry, Long> {
  @Query("select coalesce(sum(e.amountMinor),0) from LedgerEntry e where e.accountId=:id") long balance(@Param("id") UUID id);
  @Query("select coalesce(sum(e.amountMinor),0) from LedgerEntry e") long total();
  @Query("select e.transferId from LedgerEntry e group by e.transferId having sum(e.amountMinor) <> 0") List<UUID> unbalanced();
}
