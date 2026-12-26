package com.fundpulse.fund.persistence;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface AmcRepository extends Repository<Amc, Long> {

    @Query("SELECT a FROM Amc a WHERE a.providerCode IN :providers ORDER BY lower(a.name), a.id")
    List<Amc> findVisible(Collection<String> providers);

    Optional<Amc> findByCodeAndProviderCodeIn(String code, Collection<String> providers);
}
