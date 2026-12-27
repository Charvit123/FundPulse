package com.fundpulse.ingestion.source;

import com.fundpulse.fund.api.FundWriter.FundRecord;
import com.fundpulse.holdings.api.PortfolioRecord;
import com.fundpulse.officialnav.api.NavRecord;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * A source that answers about single funds, usually with a daily limit of requests. Implementations only fetch and
 * parse. They never touch the database. Every method can throw a {@link FundDataException}.
 */
public interface FundDataSource {

    /** Matches data_provider.code. */
    String providerCode();

    /** The fund with exactly this name, apart from capitals, or similar names when there is none. */
    Search find(String fundName);

    /** Published NAVs of one plan between two days. The source may leave out old ones. */
    List<NavRecord> navs(String schemeCode, LocalDate from, LocalDate to);

    /** The latest portfolio of a fund, or empty when the source has none under this name. */
    Optional<Portfolio> latestPortfolio(String fundName);

    /** @param fund null when there is no such fund */
    record Search(FundRecord fund, List<String> similarNames) {
    }

    /**
     * @param content     the answers as received
     * @param publishedOn when the fund house published it, or null when unknown
     */
    record Portfolio(PortfolioRecord record, byte[] content, LocalDate publishedOn) {
    }
}
