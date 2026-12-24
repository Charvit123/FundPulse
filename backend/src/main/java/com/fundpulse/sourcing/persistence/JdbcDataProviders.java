package com.fundpulse.sourcing.persistence;

import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import com.fundpulse.sourcing.api.PriceProviderSettings;
import com.fundpulse.sourcing.api.PriceProviderSettings.Provider;
import com.fundpulse.sourcing.api.UsageRight;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcDataProviders implements DataProviders {

    private final JdbcClient jdbc;
    private final PriceProviderSettings settings;

    JdbcDataProviders(JdbcClient jdbc, PriceProviderSettings settings, Environment environment) {
        if (settings.provider() == Provider.SYNTHETIC && environment.acceptsProfiles(Profiles.of("prod"))) {
            throw new IllegalStateException(
                    "Synthetic prices must not be used in production. Set FUNDPULSE_PRICE_PROVIDER.");
        }
        this.jdbc = jdbc;
        this.settings = settings;
    }

    @Override
    public Optional<DataProvider> activePriceProvider() {
        if (settings.provider() == Provider.NONE) {
            return Optional.empty();
        }
        // Read each time, so that withdrawing a right in the database takes effect at once.
        return Optional.of(jdbc.sql("""
                        SELECT code, name, synthetic, declared_delay_minutes, can_store, can_display, can_derive,
                               can_redistribute, can_use_commercially, rights_end_on, attribution
                        FROM data_provider WHERE code = :code
                        """)
                .param("code", settings.provider().name())
                .query((rs, row) -> map(rs))
                .single());
    }

    private static DataProvider map(ResultSet rs) throws SQLException {
        Set<UsageRight> rights = EnumSet.noneOf(UsageRight.class);
        addIf(rs, "can_store", UsageRight.STORE, rights);
        addIf(rs, "can_display", UsageRight.DISPLAY, rights);
        addIf(rs, "can_derive", UsageRight.DERIVE, rights);
        addIf(rs, "can_redistribute", UsageRight.REDISTRIBUTE, rights);
        addIf(rs, "can_use_commercially", UsageRight.COMMERCIAL, rights);
        return new DataProvider(
                rs.getString("code"),
                rs.getString("name"),
                rs.getBoolean("synthetic"),
                Duration.ofMinutes(rs.getInt("declared_delay_minutes")),
                rights,
                rs.getObject("rights_end_on", LocalDate.class),
                rs.getString("attribution"));
    }

    private static void addIf(ResultSet rs, String column, UsageRight right, Set<UsageRight> rights)
            throws SQLException {
        if (rs.getBoolean(column)) {
            rights.add(right);
        }
    }
}
