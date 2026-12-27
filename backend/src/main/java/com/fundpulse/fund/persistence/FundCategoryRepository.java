package com.fundpulse.fund.persistence;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface FundCategoryRepository extends Repository<FundCategory, Long> {

    @Query("""
            SELECT c FROM FundCategory c WHERE c.providerCode IN :providers
            ORDER BY lower(c.groupName) NULLS LAST, lower(c.name), c.validFrom, c.id
            """)
    List<FundCategory> findVisible(Collection<String> providers);

    @Query("SELECT DISTINCT c.code FROM FundCategory c WHERE c.groupName = :group AND c.providerCode IN :providers")
    Set<String> findCodes(String group, Collection<String> providers);
}
