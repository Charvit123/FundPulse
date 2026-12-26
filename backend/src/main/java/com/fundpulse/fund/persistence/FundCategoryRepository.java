package com.fundpulse.fund.persistence;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface FundCategoryRepository extends Repository<FundCategory, Long> {

    @Query("""
            SELECT c FROM FundCategory c WHERE c.providerCode IN :providers
            ORDER BY lower(c.groupName) NULLS LAST, lower(c.name), c.validFrom, c.id
            """)
    List<FundCategory> findVisible(Collection<String> providers);
}
