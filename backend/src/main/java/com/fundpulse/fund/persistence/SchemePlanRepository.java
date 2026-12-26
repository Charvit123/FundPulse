package com.fundpulse.fund.persistence;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface SchemePlanRepository extends Repository<SchemePlan, Long> {

    @Query("""
            SELECT p FROM SchemePlan p WHERE p.scheme.id IN :schemeIds AND p.providerCode IN :providers
            ORDER BY p.planType NULLS LAST, p.optionType NULLS LAST, p.schemeCode
            """)
    List<SchemePlan> findVisible(Collection<Long> schemeIds, Collection<String> providers);
}
