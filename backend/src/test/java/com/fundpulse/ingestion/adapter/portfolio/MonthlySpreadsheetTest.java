package com.fundpulse.ingestion.adapter.portfolio;

import static com.fundpulse.ingestion.adapter.portfolio.PortfolioFiles.BANK;
import static com.fundpulse.ingestion.adapter.portfolio.PortfolioFiles.HEADER;
import static com.fundpulse.ingestion.adapter.portfolio.PortfolioFiles.SOFTWARE;
import static com.fundpulse.ingestion.adapter.portfolio.PortfolioFiles.hidden;
import static com.fundpulse.ingestion.adapter.portfolio.PortfolioFiles.portfolio;
import static com.fundpulse.ingestion.adapter.portfolio.PortfolioFiles.row;
import static com.fundpulse.ingestion.adapter.portfolio.PortfolioFiles.sheet;
import static com.fundpulse.ingestion.adapter.portfolio.PortfolioFiles.with;
import static com.fundpulse.ingestion.adapter.portfolio.PortfolioFiles.xls;
import static com.fundpulse.ingestion.adapter.portfolio.PortfolioFiles.xlsx;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.fundpulse.holdings.api.AssetClass;
import com.fundpulse.holdings.api.DisclosureIssue;
import com.fundpulse.holdings.api.DisclosureIssue.Reason;
import com.fundpulse.holdings.api.HoldingRecord;
import com.fundpulse.holdings.api.PortfolioRecord;
import com.fundpulse.ingestion.adapter.portfolio.PortfolioFiles.Percent;
import com.fundpulse.ingestion.adapter.portfolio.PortfolioFiles.SheetContent;
import com.fundpulse.ingestion.source.PortfolioFormat.PortfolioFile;
import com.fundpulse.ingestion.source.PortfolioFormat.UnreadableFileException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Invented files in the usual form. No file of a real fund house was used. */
class MonthlySpreadsheetTest {

    private static final SheetContent USUAL =
            portfolio("ALC", "Alpha Large Cap Fund (An open ended equity scheme)", "November 30, 2026");

    private final MonthlySpreadsheet format = new MonthlySpreadsheet();

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void readsEveryLineWithItsFigures(boolean newFormat) {
        PortfolioFile file = format.read(newFormat ? xlsx(USUAL) : xls(USUAL));

        assertThat(file.issues()).isEmpty();
        PortfolioRecord portfolio = file.portfolios().getFirst();
        assertThat(portfolio.sheet()).isEqualTo("ALC");
        assertThat(portfolio.titles()).contains("Alpha Large Cap Fund");
        assertThat(portfolio.asOf()).isEqualTo("2026-11-30");
        assertThat(portfolio.statedTotal()).isEqualByComparingTo("1");
        assertThat(portfolio.holdings()).extracting(HoldingRecord::name).containsExactly("Demo Bank Limited",
                "Demo Software Limited", "7.5% Demo Bond 2030", "TREPS", "Net Receivables / (Payables)");
        assertThat(portfolio.holdings()).extracting(HoldingRecord::assetClass).containsExactly(
                AssetClass.EQUITY, AssetClass.EQUITY, AssetClass.DEBT, AssetClass.CASH, AssetClass.CASH);

        HoldingRecord bank = portfolio.holdings().getFirst();
        assertThat(bank.row()).isEqualTo(6);
        assertThat(bank.statedIsin()).isEqualTo(BANK);
        assertThat(bank.section()).isEqualTo("(a) Listed / awaiting listing on Stock Exchanges");
        assertThat(bank.industry()).isEqualTo("Banks");
        assertThat(bank.rating()).isNull();
        assertThat(bank.quantity()).isEqualByComparingTo("100000");
        // 5025.5 lakh rupees
        assertThat(bank.marketValue()).isEqualByComparingTo("502550000");
        assertThat(bank.weight()).isEqualByComparingTo("0.5025");
        assertThat(bank.weightText()).isEqualTo("50.25%");
        assertThat(bank.sourceText()).startsWith("Demo Bank Limited | " + BANK + " | Banks | 100000");

        HoldingRecord bond = portfolio.holdings().get(2);
        assertThat(bond.industry()).isNull();
        assertThat(bond.rating()).isEqualTo("DEMO AAA");
        assertThat(portfolio.holdings().getLast().weight()).isEqualByComparingTo("-0.0075");
        assertThat(portfolio.holdings().getLast().quantity()).isNull();
    }

    @Test
    void readsWeightsWrittenAsPercentAsTextAndAsFractions() {
        assertThat(weights(8.01, 91.99)).containsExactly("0.0801", "0.9199");
        assertThat(weights("8.01%", "91.99%")).containsExactly("0.0801", "0.9199");
        assertThat(weights("8.01", " 91.99 ")).containsExactly("0.0801", "0.9199");
        assertThat(weights(0.0801, 0.9199)).containsExactly("0.0801", "0.9199");
        assertThat(weights(101.5, "(1.50)")).containsExactly("1.015", "-0.015");
        // An unfinished file with 1% in percent format stays at 1%.
        assertThat(weights(new Percent(0.4), new Percent(0.6))).containsExactly("0.004", "0.006");
    }

    private String[] weights(Object first, Object second) {
        return format.read(xlsx(sheet("A", row("Alpha Fund as on 30-Nov-2026"), HEADER, row("Equity Shares"),
                        row("Demo Bank", BANK, "Banks", 1, 1, first),
                        row("Demo Software", SOFTWARE, "Software", 1, 1, second))))
                .portfolios().getFirst().holdings().stream()
                .map(line -> line.weight().stripTrailingZeros().toPlainString()).toArray(String[]::new);
    }

    @Test
    void keepsLinesWithMissingOrUnreadableFigures() {
        PortfolioFile file = format.read(xlsx(with(USUAL,
                row("Demo Tiny Limited", "INE000X01030", null, "n/k", "unknown", "^"),
                row("Demo Silent Limited", "INE000X01048"),
                row(null, "INE000X0104X", "Banks", 5, 1, new Percent(0.1)),
                row(null, null, null, 7, 3, new Percent(0.2)))));

        assertThat(file.portfolios().getFirst().holdings()).hasSize(8);
        HoldingRecord tiny = file.portfolios().getFirst().holdings().get(3);
        assertThat(tiny.weight()).isNull();
        assertThat(tiny.weightText()).isEqualTo("^");
        assertThat(tiny.quantity()).isNull();
        assertThat(tiny.marketValue()).isNull();
        assertThat(file.portfolios().getFirst().holdings().get(5).statedIsin()).isEqualTo("INE000X0104X");
        assertThat(file.issues()).extracting(DisclosureIssue::reason, DisclosureIssue::row).containsExactlyInAnyOrder(
                tuple(Reason.INVALID_QUANTITY, 13),
                tuple(Reason.INVALID_VALUE, 13),
                tuple(Reason.UNIDENTIFIED_LINE, 16));
    }

    @Test
    void doesNotGuessTheKindOfAnAssetOrTheUnitOfAValue() {
        Object[] header = Arrays.copyOf(HEADER, HEADER.length);
        header[4] = "Market Value";
        PortfolioFile file = format.read(xlsx(sheet("A", row("Alpha Fund as on 30-Nov-2026"), header,
                row("Something new"), row("Demo Bank", BANK, "Banks", 1, 1, 60),
                row("Equity Shares"), row("Demo Foreign Inc", "US00000X0108", "Software", 1, 1, 30),
                row("Equity Futures"), row("Demo Software Dec 2026", null, "Software", -5, 1, 10))));

        assertThat(file.portfolios().getFirst().holdings()).extracting(HoldingRecord::assetClass)
                .containsExactly(null, AssetClass.FOREIGN_EQUITY, AssetClass.DERIVATIVE);
        assertThat(file.portfolios().getFirst().holdings()).extracting(HoldingRecord::marketValue).containsOnlyNulls();
        assertThat(file.issues()).extracting(DisclosureIssue::reason).containsExactly(Reason.VALUE_UNIT_UNKNOWN);
    }

    @Test
    void findsColumnsByTheirHeadings() {
        PortfolioFile file = format.read(xlsx(sheet("A", row("Alpha Fund as on 30-Nov-2026"),
                row("Sr. No.", "ISIN Code", "Name of Instrument", "Rating", "Industry", "% to NAV", "Qty",
                        "Market value (Rs. in Crores)"),
                row(null, null, "Equity Shares"),
                row(1, BANK, "Demo Bank", null, "Banks", 100, 10, 2.5))));

        HoldingRecord bank = file.portfolios().getFirst().holdings().getFirst();
        assertThat(bank.marketValue()).isEqualByComparingTo("25000000");
        assertThat(bank.quantity()).isEqualByComparingTo("10");
        assertThat(bank.industry()).isEqualTo("Banks");
        assertThat(bank.weight()).isEqualByComparingTo("1");
    }

    @Test
    void reportsEverySheetThatItDoesNotUse() {
        SheetContent twoWeights = sheet("Two", row("Alpha Fund as on 30-Nov-2026"),
                row("Name of the Instrument", "ISIN", "% to Net Assets", "% to NAV"), row("x", BANK, 1, 2));
        SheetContent noIsin = sheet("NoIsin", row("Alpha Fund as on 30-Nov-2026"),
                row("Name of the Instrument", "% to Net Assets"), row("x", 100));
        PortfolioFile file = format.read(xlsx(sheet("Index", row("Schemes"), row("Alpha Fund")), twoWeights, noIsin,
                hidden(portfolio("Old", "Alpha Fund", "October 31, 2026")),
                portfolio("NoDay", "Alpha Fund", "05/06/2026"),
                sheet("TwoDays", row("Alpha Fund as on 30-Nov-2026"), row("Portfolio as on 31 October 2026"), HEADER)));

        assertThat(file.portfolios()).isEmpty();
        assertThat(file.issues()).extracting(DisclosureIssue::sheet, DisclosureIssue::reason).containsExactly(
                tuple("Index", Reason.NO_HOLDINGS_TABLE),
                tuple("Two", Reason.COLUMNS_UNCLEAR),
                tuple("NoIsin", Reason.COLUMNS_UNCLEAR),
                tuple("Old", Reason.HIDDEN_SHEET),
                tuple("NoDay", Reason.DATE_NOT_FOUND),
                tuple("TwoDays", Reason.DATE_AMBIGUOUS));
    }

    @Test
    void reportsLinesBelowTheGrandTotalButNotNotes() {
        SheetContent base = portfolio("A", "Alpha Fund", "30 Nov 2026");
        base = new SheetContent("A", new ArrayList<>(base.rows()), false);
        base.rows().add(row("Demo Late Limited", "INE000X01030", "Banks", 1, 1, new Percent(1)));

        PortfolioFile file = format.read(xlsx(base));
        assertThat(file.portfolios().getFirst().holdings()).hasSize(5);
        assertThat(file.issues()).extracting(DisclosureIssue::reason).containsExactly(Reason.LINE_AFTER_TOTAL);
        assertThat(file.issues().getFirst().source()).contains("Demo Late Limited");
    }

    @Test
    void refusesFilesThatAreNotSpreadsheets() {
        byte[] usual = xlsx(USUAL);
        for (byte[] content : new byte[][]{{}, "<html>Moved</html>".getBytes(StandardCharsets.UTF_8),
                Arrays.copyOf(usual, usual.length / 2)}) {
            assertThatThrownBy(() -> format.read(content)).isInstanceOf(UnreadableFileException.class)
                    .hasMessageContaining("could not be read");
        }
    }

    @Test
    void readsADateCell() {
        PortfolioFile file = format.read(xlsx(sheet("A", row("Alpha Fund"),
                row("Portfolio as on", LocalDate.of(2026, 11, 30)), HEADER, row("x", BANK, null, 1, 1, 100))));
        assertThat(file.portfolios()).extracting(PortfolioRecord::asOf).containsExactly(LocalDate.of(2026, 11, 30));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Portfolio as on November 30,2026 | 2026-11-30",
            "as on 30th November, 2026 | 2026-11-30",
            "Monthly portfolio as at 30-Nov-26 | ",
            "MONTHLY PORTFOLIO AS OF 01 SEPT 2026 | 2026-09-01",
            "Launched 1 May 2010, portfolio as on 30-NOV-2026 | 2026-11-30",
            "as on 31 November 2026 | ",
            "30.11.2026 | "})
    void readsOnlyClearDates(String title, LocalDate expected) {
        assertThat(TitleReader.days(List.of(title)))
                .isEqualTo(expected == null ? Set.of() : Set.of(expected));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Scheme Name : Alpha Fund | Alpha Fund",
            "Alpha Fund (An Open Ended Equity Scheme) | Alpha Fund",
            "Portfolio Statement of Alpha Fund as on 30 Nov 2026 | Alpha Fund",
            "Alpha Fund (Series II) | Alpha Fund (Series II)",
            "Alpha Fund - Segregated Portfolio 1 | Alpha Fund - Segregated Portfolio 1"})
    void findsTheSchemeNameWithoutChangingIt(String title, String expected) {
        assertThat(TitleReader.schemeName(title)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "equity & equity related | EQUITY", "equity futures | DERIVATIVE", "index / stock options | DERIVATIVE",
            "foreign securities and equity shares | FOREIGN_EQUITY", "government securities | DEBT",
            "non-convertible debentures | DEBT", "optionally convertible debentures | DEBT",
            "money market instruments | MONEY_MARKET", "treasury bills | MONEY_MARKET",
            "units of mutual funds | MUTUAL_FUND", "reit/invit instruments | REIT_INVIT",
            "reverse repo / treps | CASH", "others | OTHER", "gold | "})
    void knowsTheHeadings(String heading, AssetClass expected) {
        assertThat(Headings.assetClass(heading)).isEqualTo(expected);
    }
}
