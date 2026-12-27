package com.fundpulse.sourcing.persistence;

import com.fundpulse.shared.api.InvalidInputException;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.shared.api.ResourceNotFoundException;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import com.fundpulse.sourcing.api.ProviderRegistry;
import com.fundpulse.sourcing.api.UsageRight;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class JdbcProviderRegistry implements ProviderRegistry {

    private final JdbcClient jdbc;
    private final DataProviders providers;
    private final Clock clock;

    JdbcProviderRegistry(JdbcClient jdbc, DataProviders providers, Clock clock) {
        this.jdbc = jdbc;
        this.providers = providers;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Entry> all() {
        Set<String> inUse = inUse();
        return jdbc.sql("SELECT * FROM data_provider ORDER BY synthetic, code")
                .query((rs, row) -> entry(rs, inUse)).list();
    }

    @Override
    @Transactional
    public Change recordRights(String code, Rights rights, String reviewer) {
        Entry before = locked(code);
        if (before.provider().synthetic()) {
            throw new InvalidInputException("code", "belongs to invented data, whose rights are fixed");
        }
        if (!rights.rights().isEmpty() && rights.evidenceUrl() == null) {
            throw new InvalidInputException("evidenceUrl", "is needed to give a right");
        }
        jdbc.sql("""
                        UPDATE data_provider
                        SET can_store = :store, can_display = :display, can_derive = :derive,
                            can_redistribute = :redistribute, can_use_commercially = :commercial,
                            rights_end_on = :endOn, evidence_url = COALESCE(:evidence, evidence_url),
                            reviewed_by = :reviewer, reviewed_on = :today
                        WHERE code = :code
                        """)
                .param("store", rights.rights().contains(UsageRight.STORE))
                .param("display", rights.rights().contains(UsageRight.DISPLAY))
                .param("derive", rights.rights().contains(UsageRight.DERIVE))
                .param("redistribute", rights.rights().contains(UsageRight.REDISTRIBUTE))
                .param("commercial", rights.rights().contains(UsageRight.COMMERCIAL))
                .param("endOn", rights.endOn())
                .param("evidence", rights.evidenceUrl())
                .param("reviewer", reviewer)
                .param("today", MarketTime.dateOf(clock.instant()))
                .param("code", code)
                .update();
        return new Change(before, locked(code));
    }

    /** Two operators at the same time follow each other, so that both see the true state before their change. */
    private Entry locked(String code) {
        Set<String> inUse = inUse();
        return jdbc.sql("SELECT * FROM data_provider WHERE code = :code FOR UPDATE")
                .param("code", code)
                .query((rs, row) -> entry(rs, inUse))
                .optional()
                .orElseThrow(() -> new ResourceNotFoundException("There is no data source with this code."));
    }

    private Set<String> inUse() {
        return Stream.of(providers.activePriceProvider(), providers.activeNavProvider(),
                        providers.activeFundDataProvider())
                .flatMap(provider -> provider.map(DataProvider::code).stream())
                .collect(Collectors.toSet());
    }

    private static Entry entry(ResultSet rs, Set<String> inUse) throws SQLException {
        DataProvider provider = JdbcDataProviders.map(rs);
        return new Entry(provider, inUse.contains(provider.code()), rs.getString("evidence_url"),
                rs.getString("reviewed_by"), rs.getObject("reviewed_on", LocalDate.class));
    }
}
