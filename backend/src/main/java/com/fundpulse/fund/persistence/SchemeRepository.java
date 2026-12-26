package com.fundpulse.fund.persistence;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface SchemeRepository extends Repository<Scheme, Long>, JpaSpecificationExecutor<Scheme> {

    @Override
    @EntityGraph(attributePaths = {"amc", "category", "benchmark"})
    Page<Scheme> findAll(Specification<Scheme> filter, Pageable page);

    @Override
    @EntityGraph(attributePaths = {"amc", "category", "benchmark", "mergedIntoScheme"})
    Optional<Scheme> findOne(Specification<Scheme> filter);

    /** Counts the schemes that {@link SchemeFilters#visible} lets through. */
    @Query("""
            SELECT s.amc.id AS amcId, count(s) AS schemes FROM Scheme s LEFT JOIN s.category c
            WHERE s.providerCode IN :providers AND (c IS NULL OR c.providerCode IN :providers)
              AND EXISTS (SELECT 1 FROM SchemePlan p WHERE p.scheme = s AND p.providerCode IN :providers)
            GROUP BY s.amc.id
            """)
    List<AmcCount> countByAmc(Collection<String> providers);

    @Query("SELECT s.id AS id, s.name AS name FROM Scheme s WHERE s.amc.id = :amcId")
    List<SchemeName> findNames(long amcId);

    @Query("""
            SELECT s.id FROM Scheme s
            WHERE s.status IS NULL OR s.status = com.fundpulse.fund.domain.SchemeStatus.ACTIVE
            """)
    Set<Long> findRunningIds();

    interface SchemeName {
        Long getId();

        String getName();
    }

    interface AmcCount {
        Long getAmcId();

        long getSchemes();
    }
}
