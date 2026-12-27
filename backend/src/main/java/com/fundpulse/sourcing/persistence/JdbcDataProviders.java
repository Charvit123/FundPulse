package com.fundpulse.sourcing.persistence;

import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import com.fundpulse.sourcing.api.FundDataProviderSettings;
import com.fundpulse.sourcing.api.NavProviderSettings;
import com.fundpulse.sourcing.api.PriceProviderSettings;
import com.fundpulse.sourcing.api.PriceProviderSettings.Provider;
import com.fundpulse.sourcing.api.UsageRight;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcDataProviders implements DataProviders {

    private static final String SELECT = """
            SELECT code, name, synthetic, declared_delay_minutes, can_store, can_display, can_derive,
                   can_redistribute, can_use_commercially, rights_end_on, attribution, private_use_only
            FROM data_provider
            """;

    private final JdbcClient jdbc;
    private final PriceProviderSettings settings;
    private final NavProviderSettings navSettings;
    private final FundDataProviderSettings fundDataSettings;
    private final Clock clock;
    private final boolean production;
    private final boolean hosted;

    JdbcDataProviders(JdbcClient jdbc, PriceProviderSettings settings, NavProviderSettings navSettings,
            FundDataProviderSettings fundDataSettings, Clock clock, Environment environment) {
        this.jdbc = jdbc;
        this.settings = settings;
        this.navSettings = navSettings;
        this.fundDataSettings = fundDataSettings;
        this.clock = clock;
        this.production = environment.acceptsProfiles(Profiles.of("prod"));
        this.hosted = environment.acceptsProfiles(Profiles.of("hosted"));
    }

    @Override
    public Optional<DataProvider> activePriceProvider() {
        if (settings.provider() == Provider.NONE) {
            return Optional.empty();
        }
        return find(settings.provider().name());
    }

    @Override
    public Optional<DataProvider> activeNavProvider() {
        if (navSettings.provider() == NavProviderSettings.Provider.NONE) {
            return Optional.empty();
        }
        return find(navSettings.provider().name());
    }

    @Override
    public Optional<DataProvider> activeFundDataProvider() {
        if (fundDataSettings.provider() == FundDataProviderSettings.Provider.NONE) {
            return Optional.empty();
        }
        return find(fundDataSettings.provider().name());
    }

    /** Reads each time, so that withdrawing a right in the database takes effect at once. */
    @Override
    public Optional<DataProvider> find(String code) {
        return jdbc.sql(SELECT + "WHERE code = :code").param("code", code).query((rs, row) -> usable(rs)).optional();
    }

    @Override
    public List<DataProvider> displayable() {
        LocalDate today = MarketTime.dateOf(clock.instant());
        return jdbc.sql(SELECT + "WHERE can_display ORDER BY code")
                .query((rs, row) -> usable(rs))
                .list().stream()
                .filter(provider -> provider.allows(UsageRight.DISPLAY, today))
                .filter(provider -> !(production && provider.synthetic()))
                .toList();
    }

    /** Rights that hold only on the user's own computer count for nothing on a server. */
    private DataProvider usable(ResultSet rs) throws SQLException {
        DataProvider recorded = map(rs);
        return hosted && rs.getBoolean("private_use_only")
                ? new DataProvider(recorded.code(), recorded.name(), recorded.synthetic(), recorded.declaredDelay(),
                        Set.of(), recorded.rightsEndOn(), recorded.attribution())
                : recorded;
    }

    /** With the rights as recorded. */
    static DataProvider map(ResultSet rs) throws SQLException {
        Set<UsageRight> rights = EnumSet.noneOf(UsageRight.class);
        addIf(rs, "can_store", UsageRight.STORE, rights);
        addIf(rs, "can_display", UsageRight.DISPLAY, rights);
        addIf(rs, "can_derive", UsageRight.DERIVE, rights);
        addIf(rs, "can_redistribute", UsageRight.REDISTRIBUTE, rights);
        addIf(rs, "can_use_commercially", UsageRight.COMMERCIAL, rights);
        Integer delayMinutes = rs.getObject("declared_delay_minutes", Integer.class);
        return new DataProvider(
                rs.getString("code"),
                rs.getString("name"),
                rs.getBoolean("synthetic"),
                delayMinutes == null ? null : Duration.ofMinutes(delayMinutes),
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
