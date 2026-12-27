package com.fundpulse.fund.persistence;

import com.fundpulse.fund.api.FundWriter;
import com.fundpulse.fund.api.OptionType;
import com.fundpulse.fund.api.PlanType;
import com.fundpulse.fund.domain.CategoryText;
import com.fundpulse.shared.api.Isin;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Uses SQL, because the entities are for reading only. */
@Repository
class JdbcFundWriter implements FundWriter {

    private static final int LONGEST_CODE = 60;

    private final JdbcClient jdbc;

    JdbcFundWriter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public void save(FundRecord fund, String provider, LocalDate asOf, long runId) {
        Origin origin = new Origin(provider, asOf, runId);
        CategoryText category = fund.category() == null || fund.category().isBlank() ? null
                : CategoryText.of(fund.category());
        long amcId = amc(fund.amcName().strip(), origin);
        Long categoryId = category == null ? null : category(category, origin);
        long schemeId = origin.in(jdbc.sql("""
                        INSERT INTO scheme (amc_id, category_id, name, structure, provider_code, source_as_of,
                                            ingestion_run_id)
                        VALUES (:amc, :category, :name, :structure, :provider, :asOf, :run)
                        ON CONFLICT (amc_id, name) DO UPDATE
                        SET category_id = excluded.category_id, structure = excluded.structure,
                            source_as_of = excluded.source_as_of, ingestion_run_id = excluded.ingestion_run_id,
                            updated_at = now()
                        WHERE scheme.provider_code = excluded.provider_code
                        RETURNING id
                        """))
                .param("amc", amcId)
                .param("category", categoryId)
                .param("name", fund.name().strip())
                .param("structure", category == null || category.structure() == null ? null
                        : category.structure().name())
                .query(Long.class).optional()
                .orElseThrow(() -> new FundConflictException("Another source already has " + fund.name() + "."));
        fund.plans().forEach(plan -> savePlan(schemeId, plan, origin));
    }

    private long amc(String name, Origin origin) {
        Long known = jdbc.sql("SELECT id FROM amc WHERE provider_code = :provider AND name = :name")
                .param("provider", origin.provider()).param("name", name).query(Long.class).optional().orElse(null);
        if (known != null) {
            return known;
        }
        return origin.in(jdbc.sql("""
                        INSERT INTO amc (code, name, provider_code, source_as_of, ingestion_run_id)
                        VALUES (:code, :name, :provider, :asOf, :run) RETURNING id
                        """))
                .param("code", freeCode("amc", name.replaceFirst("(?i)\\s+mutual fund$", "")))
                .param("name", name)
                .query(Long.class).single();
    }

    private long category(CategoryText category, Origin origin) {
        Long known = jdbc.sql("""
                        SELECT id FROM fund_category
                        WHERE provider_code = :provider AND name = :name AND valid_from IS NULL
                          AND group_name IS NOT DISTINCT FROM :group::TEXT
                        """)
                .param("provider", origin.provider()).param("name", category.name()).param("group", category.group())
                .query(Long.class).optional().orElse(null);
        if (known != null) {
            return known;
        }
        return origin.in(jdbc.sql("""
                        INSERT INTO fund_category (code, group_name, name, provider_code, source_as_of, ingestion_run_id)
                        VALUES (:code, :group, :name, :provider, :asOf, :run) RETURNING id
                        """))
                .param("code", freeCode("fund_category",
                        (category.group() == null ? "" : category.group() + " ") + category.name()))
                .param("group", category.group())
                .param("name", category.name())
                .query(Long.class).single();
    }

    private void savePlan(long schemeId, PlanRecord plan, Origin origin) {
        PlanType type = planType(plan.plan());
        OptionType option = optionType(plan.option());
        int saved = origin.in(jdbc.sql("""
                        INSERT INTO scheme_plan (scheme_id, scheme_code, isin, isin_reinvestment, plan_type, option_type,
                                                 source_plan, source_option, provider_code, source_as_of,
                                                 ingestion_run_id)
                        VALUES (:scheme, :code, :isin, :reinvestment, :type, :option, :sourcePlan, :sourceOption,
                                :provider, :asOf, :run)
                        ON CONFLICT (scheme_code) DO UPDATE
                        SET scheme_id = excluded.scheme_id, isin = excluded.isin,
                            isin_reinvestment = excluded.isin_reinvestment, plan_type = excluded.plan_type,
                            option_type = excluded.option_type, source_plan = excluded.source_plan,
                            source_option = excluded.source_option, source_as_of = excluded.source_as_of,
                            ingestion_run_id = excluded.ingestion_run_id, updated_at = now()
                        WHERE scheme_plan.provider_code = excluded.provider_code
                        """))
                .param("scheme", schemeId)
                .param("code", plan.schemeCode())
                .param("isin", Isin.valid(plan.isin()))
                .param("reinvestment", Isin.valid(plan.isinReinvestment()))
                .param("type", type == null ? null : type.name())
                .param("option", option == null ? null : option.name())
                .param("sourcePlan", plan.plan())
                .param("sourceOption", plan.option())
                .update();
        if (saved == 0) {
            throw new FundConflictException("Another source already has the scheme code " + plan.schemeCode() + ".");
        }
    }

    /** Only clear words count. Anything else stays empty and is shown in the source's words. */
    private static PlanType planType(String text) {
        return switch (text == null ? "" : text.strip().toLowerCase(Locale.ROOT)) {
            case "direct", "direct plan" -> PlanType.DIRECT;
            case "regular", "regular plan" -> PlanType.REGULAR;
            default -> null;
        };
    }

    private static OptionType optionType(String text) {
        String option = text == null ? "" : text.strip().toLowerCase(Locale.ROOT);
        if (option.equals("growth") || option.equals("growth option")) {
            return OptionType.GROWTH;
        }
        return option.contains("idcw") ? OptionType.IDCW : null;
    }

    /** For addresses. A code that something else has gets a number. */
    private String freeCode(String table, String name) {
        String code = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
        code = code.substring(0, Math.min(code.length(), LONGEST_CODE - 3)).replaceAll("^-+|-+$", "");
        String base = code.isEmpty() ? "unnamed" : code;
        String free = base;
        for (int number = 2; isTaken(table, free); number++) {
            free = base + "-" + number;
        }
        return free;
    }

    private boolean isTaken(String table, String code) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM " + table + " WHERE code = :code)").param("code", code)
                .query(Boolean.class).single();
    }

    @Override
    @Transactional(readOnly = true)
    public List<StoredFund> fundsFrom(String provider) {
        Map<Long, StoredFund> funds = new LinkedHashMap<>();
        jdbc.sql("""
                        SELECT s.id, s.amc_id, s.name, s.source_as_of, p.id AS plan_id, p.scheme_code
                        FROM scheme s JOIN scheme_plan p ON p.scheme_id = s.id AND p.provider_code = s.provider_code
                        WHERE s.provider_code = :provider ORDER BY s.id, p.id
                        """)
                .param("provider", provider)
                .query(rs -> {
                    long id = rs.getLong("id");
                    if (!funds.containsKey(id)) {
                        funds.put(id, new StoredFund(id, rs.getLong("amc_id"), rs.getString("name"),
                                rs.getObject("source_as_of", LocalDate.class), new ArrayList<>()));
                    }
                    funds.get(id).plans().add(new StoredPlan(rs.getLong("plan_id"), rs.getString("scheme_code")));
                });
        return List.copyOf(funds.values());
    }

    private record Origin(String provider, LocalDate asOf, long runId) {

        private JdbcClient.StatementSpec in(JdbcClient.StatementSpec statement) {
            return statement.param("provider", provider).param("asOf", asOf).param("run", runId);
        }
    }
}
