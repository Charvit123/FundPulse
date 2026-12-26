package com.fundpulse.holdings.domain;

import com.fundpulse.holdings.api.HoldingRecord;
import com.fundpulse.holdings.api.PortfolioRecord;
import com.fundpulse.shared.api.Isin;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A portfolio that can be stored, with the scheme it belongs to.
 *
 * @param fingerprint equal for portfolios with the same lines in any order. How a weight is written, such as
 *                    "8.0%" or "8.00%", makes no difference
 */
public record ValidPortfolio(long schemeId, String schemeName, PortfolioRecord record, String fingerprint) {

    static ValidPortfolio of(long schemeId, String schemeName, PortfolioRecord record) {
        return new ValidPortfolio(schemeId, schemeName, record, fingerprint(record));
    }

    /** The valid ISIN of a line, or null. */
    public static String isin(HoldingRecord holding) {
        return Isin.valid(holding.statedIsin());
    }

    private static String fingerprint(PortfolioRecord record) {
        String content = text(record.statedTotal()) + "\n" + record.holdings().stream()
                .map(line -> Stream.of(line.name(), line.statedIsin(), line.assetClass(), line.section(),
                                line.industry(), line.rating(), text(line.quantity()), text(line.marketValue()),
                                line.weight() == null ? line.weightText() : text(line.weight()))
                        .map(value -> value == null ? "" : value.toString())
                        .collect(Collectors.joining("\t")))
                .sorted()
                .collect(Collectors.joining("\n"));
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every Java platform has SHA-256", e);
        }
    }

    private static String text(BigDecimal value) {
        return value == null ? "" : value.stripTrailingZeros().toPlainString();
    }
}
