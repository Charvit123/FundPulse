package com.fundpulse.holdings.domain;

import com.fundpulse.holdings.api.DisclosureIssue;
import com.fundpulse.holdings.api.DisclosureIssue.Reason;
import com.fundpulse.holdings.api.HoldingRecord;
import com.fundpulse.holdings.api.PortfolioRecord;
import com.fundpulse.shared.api.Isin;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Decides which portfolios can be stored, and for which scheme. It never changes a figure or guesses a scheme. */
final class PortfolioChecks {

    private static final BigDecimal LOWEST_TOTAL = new BigDecimal("0.98");
    private static final BigDecimal HIGHEST_TOTAL = new BigDecimal("1.02");
    /** Rounded weights of many lines can differ this much from the stated total. */
    private static final BigDecimal TOTAL_TOLERANCE = new BigDecimal("0.005");
    /** The first Indian mutual fund started in 1964, so an earlier date is a mistake. */
    private static final LocalDate EARLIEST = LocalDate.of(1964, 1, 1);

    private PortfolioChecks() {
    }

    /** @param schemes names of the fund house's schemes by ID */
    static Checked check(List<PortfolioRecord> portfolios, Map<Long, String> schemes, LocalDate today) {
        List<DisclosureIssue> issues = new ArrayList<>();
        Map<List<Object>, List<ValidPortfolio>> usable = new LinkedHashMap<>();
        for (PortfolioRecord portfolio : portfolios) {
            Set<Long> named = schemesNamedIn(portfolio.titles(), schemes);
            BigDecimal total = total(portfolio.holdings());
            Reason problem = problem(portfolio, named.size(), total, today);
            if (problem != null) {
                issues.add(new DisclosureIssue(portfolio.sheet(), null, problem, detail(problem, portfolio, total)));
                continue;
            }
            long scheme = named.iterator().next();
            usable.computeIfAbsent(List.of(scheme, portfolio.asOf()), key -> new ArrayList<>())
                    .add(ValidPortfolio.of(scheme, schemes.get(scheme), portfolio));
        }
        List<ValidPortfolio> valid = new ArrayList<>();
        usable.values().forEach(same -> {
            if (same.stream().map(ValidPortfolio::fingerprint).distinct().count() > 1) {
                // Nothing says which one is right, so none is used.
                same.forEach(portfolio -> issues.add(new DisclosureIssue(portfolio.record().sheet(), null,
                        Reason.CONFLICTING_PORTFOLIOS, portfolio.schemeName())));
                return;
            }
            valid.add(same.getFirst());
            issues.addAll(remarks(same.getFirst().record()));
        });
        return new Checked(valid, issues);
    }

    /** The sum of the weights that are known. */
    private static BigDecimal total(List<HoldingRecord> holdings) {
        return holdings.stream().map(HoldingRecord::weight).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Only a complete name counts, because "Alpha Fund" is also a part of "Super Alpha Fund" and "Alpha Fund II". */
    private static Set<Long> schemesNamedIn(List<String> titles, Map<Long, String> schemes) {
        Set<String> stated = titles.stream().map(PortfolioChecks::comparable).collect(Collectors.toSet());
        return schemes.entrySet().stream()
                .filter(scheme -> stated.contains(comparable(scheme.getValue())))
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
    }

    private static String comparable(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[\\s\\u00A0]+", " ").strip();
    }

    private static Reason problem(PortfolioRecord portfolio, int schemes, BigDecimal total, LocalDate today) {
        if (portfolio.asOf().isAfter(today) || portfolio.asOf().isBefore(EARLIEST)) {
            return Reason.IMPLAUSIBLE_DATE;
        }
        if (schemes != 1) {
            return schemes == 0 ? Reason.UNKNOWN_SCHEME : Reason.SCHEME_AMBIGUOUS;
        }
        if (portfolio.holdings().isEmpty()) {
            return Reason.NO_HOLDINGS;
        }
        boolean addsUp = total.compareTo(LOWEST_TOTAL) >= 0 && total.compareTo(HIGHEST_TOTAL) <= 0;
        return addsUp ? null : Reason.WEIGHTS_DO_NOT_ADD_UP;
    }

    private static String detail(Reason problem, PortfolioRecord portfolio, BigDecimal total) {
        return switch (problem) {
            case IMPLAUSIBLE_DATE -> portfolio.asOf().toString();
            case WEIGHTS_DO_NOT_ADD_UP -> percent(total);
            default -> String.join(" | ", portfolio.titles());
        };
    }

    /** Problems that do not keep a portfolio or line from being stored. */
    private static List<DisclosureIssue> remarks(PortfolioRecord portfolio) {
        List<DisclosureIssue> issues = new ArrayList<>();
        BigDecimal total = total(portfolio.holdings());
        BigDecimal stated = portfolio.statedTotal();
        if (stated != null && stated.subtract(total).abs().compareTo(TOTAL_TOLERANCE) > 0) {
            issues.add(new DisclosureIssue(portfolio.sheet(), null, Reason.TOTAL_DIFFERS,
                    "stated " + percent(stated) + ", lines " + percent(total)));
        }
        Map<String, Long> lines = portfolio.holdings().stream().map(ValidPortfolio::isin).filter(Objects::nonNull)
                .collect(Collectors.groupingBy(isin -> isin, Collectors.counting()));
        for (HoldingRecord holding : portfolio.holdings()) {
            String isin = ValidPortfolio.isin(holding);
            if (holding.statedIsin() != null && isin == null) {
                issues.add(issue(portfolio, holding, Reason.INVALID_ISIN));
            } else if (isin != null && lines.get(isin) > 1) {
                issues.add(issue(portfolio, holding, Reason.REPEATED_ISIN));
            }
            if (holding.name() == null) {
                issues.add(issue(portfolio, holding, Reason.MISSING_NAME));
            }
            if (holding.assetClass() == null) {
                issues.add(issue(portfolio, holding, Reason.UNKNOWN_ASSET_CLASS));
            }
            if (holding.weight() == null) {
                issues.add(issue(portfolio, holding,
                        holding.weightText() == null ? Reason.MISSING_WEIGHT : Reason.WEIGHT_NOT_A_NUMBER));
            }
        }
        return issues;
    }

    private static DisclosureIssue issue(PortfolioRecord portfolio, HoldingRecord holding, Reason reason) {
        return new DisclosureIssue(portfolio.sheet(), holding.row(), reason, holding.sourceText());
    }

    private static String percent(BigDecimal fraction) {
        return fraction.movePointRight(2).stripTrailingZeros().toPlainString() + "%";
    }

    record Checked(List<ValidPortfolio> valid, List<DisclosureIssue> issues) {
    }
}
