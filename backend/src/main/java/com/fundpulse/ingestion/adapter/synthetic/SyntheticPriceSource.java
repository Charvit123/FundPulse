package com.fundpulse.ingestion.adapter.synthetic;

import com.fundpulse.ingestion.source.PriceSession;
import com.fundpulse.ingestion.source.PriceSource;
import com.fundpulse.marketdata.api.DailyPriceRecord;
import com.fundpulse.marketdata.api.PriceRecord;
import com.fundpulse.marketdata.api.SecurityRecord;
import com.fundpulse.shared.api.MarketTime;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Invented prices for invented companies, for development and tests. It behaves like a feed delayed by
 * 15 minutes and always gives the same price for the same company and minute.
 */
@Component
@ConditionalOnProperty(name = "fundpulse.market-data.provider", havingValue = "SYNTHETIC")
class SyntheticPriceSource implements PriceSource {

    static final Duration DELAY = Duration.ofMinutes(15);
    private static final int MAX_MOVE_BASIS_POINTS = 200;

    private static final List<Company> COMPANIES = List.of(
            new Company("DEMOBANK", "Demo Bank (simulated)", "1650.00"),
            new Company("DEMOSOFT", "Demo Software (simulated)", "3420.50"),
            new Company("DEMOAUTO", "Demo Motors (simulated)", "985.25"),
            new Company("DEMOPHARMA", "Demo Pharma (simulated)", "1210.00"),
            new Company("DEMOFOODS", "Demo Foods (simulated)", "540.75"),
            new Company("DEMOENERGY", "Demo Energy (simulated)", "2875.00"),
            new Company("DEMOSTEEL", "Demo Steel (simulated)", "142.30"),
            new Company("DEMOTELE", "Demo Telecom (simulated)", "1095.60"));

    @Override
    public String providerCode() {
        return "SYNTHETIC";
    }

    @Override
    public PriceSession open(Set<String> isins) {
        return new Session();
    }

    private static final class Session implements PriceSession {

        @Override
        public SecurityList securities(LocalDate date) {
            return new SecurityList(date, COMPANIES.stream()
                    .map(company -> new SecurityRecord(company.symbol(), company.symbol(), "EQ", company.name(), null))
                    .toList());
        }

        /** One "file" per run: the newest minute that the delay allows. Its name is the minute itself. */
        @Override
        public List<String> priceFiles(LocalDate tradeDate, Instant now) {
            Instant minute = Instant.ofEpochSecond(now.minus(DELAY).getEpochSecond() / 60 * 60);
            return MarketTime.dateOf(minute).equals(tradeDate) ? List.of(minute.toString()) : List.of();
        }

        @Override
        public PriceFile read(LocalDate tradeDate, String fileName) {
            Instant time = Instant.parse(fileName);
            return new PriceFile(null, COMPANIES.stream().map(company -> price(company, time)).toList());
        }

        /** Every invented day ends at the price from which the next one starts. */
        @Override
        public Optional<DailyFile> dailyPrices(LocalDate tradeDate) {
            return Optional.of(new DailyFile("DAILY", null, COMPANIES.stream().map(company -> {
                BigDecimal close = new BigDecimal(company.previousClose());
                return new DailyPriceRecord(company.symbol(), "EQ", null, null, null, close, close, null);
            }).toList()));
        }

        @Override
        public void close() {
            // Nothing to close.
        }
    }

    private static PriceRecord price(Company company, Instant time) {
        BigDecimal base = new BigDecimal(company.previousClose());
        BigDecimal factor = BigDecimal.ONE.add(BigDecimal.valueOf(basisPoints(company, time), 4));
        return new PriceRecord(company.symbol(), time, base.multiply(factor).setScale(2, RoundingMode.HALF_EVEN),
                base, null);
    }

    /** A smooth wave between -200 and +200 basis points, at a different phase and speed for each company. */
    private static long basisPoints(Company company, Instant time) {
        long minute = time.getEpochSecond() / 60;
        int seed = Math.floorMod(company.symbol().hashCode(), 360);
        return Math.round(MAX_MOVE_BASIS_POINTS * Math.sin(Math.toRadians(minute * (1 + seed % 3) + seed)));
    }

    private record Company(String symbol, String name, String previousClose) {
    }
}
