package com.fundpulse.fund.persistence;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface SchemePlanRepository extends Repository<SchemePlan, Long> {

    @Query("""
            SELECT p.id AS id, p.schemeCode AS schemeCode, p.isin AS isin, p.isinReinvestment AS isinReinvestment
            FROM SchemePlan p
            """)
    List<Identity> findIdentities();

    @Query("""
            SELECT p FROM SchemePlan p WHERE p.scheme.id IN :schemeIds AND p.providerCode IN :providers
            ORDER BY p.planType NULLS LAST, p.optionType NULLS LAST, p.schemeCode
            """)
    List<SchemePlan> findVisible(Collection<Long> schemeIds, Collection<String> providers);

    @Query("""
            SELECT p.id FROM SchemePlan p
            WHERE p.scheme.status IS NULL OR p.scheme.status = com.fundpulse.fund.domain.SchemeStatus.ACTIVE
            """)
    Set<Long> findRunningIds();

    interface Identity {
        Long getId();

        String getSchemeCode();

        String getIsin();

        String getIsinReinvestment();
    }
}
