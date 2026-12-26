package com.fundpulse.ingestion.adapter.portfolio;

import com.fundpulse.holdings.api.AssetClass;
import com.fundpulse.holdings.api.DisclosureIssue;
import com.fundpulse.holdings.api.DisclosureIssue.Reason;
import com.fundpulse.holdings.api.HoldingRecord;
import com.fundpulse.holdings.api.PortfolioRecord;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;

/** Reads one sheet from top to bottom: titles, the header row, then sections with their lines. */
final class SheetReader {

    private static final int LAST_HEADER_ROW = 40;
    private static final int MOST_ROWS = 10_000;
    private static final BigDecimal LARGEST_NUMBER = new BigDecimal("1e15");
    private static final BigDecimal LARGEST_WEIGHT = new BigDecimal("100");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final Sheet sheet;
    private final Cells cells;
    private final List<DisclosureIssue> issues = new ArrayList<>();
    private final List<HoldingRecord> holdings = new ArrayList<>();
    private Columns columns;
    private boolean anyPercentFormat;
    private BigDecimal statedTotal;
    private boolean ended;

    /** The heading of the current section, and what it means. A subtotal ends the meaning but a subsection restores it. */
    private String section;
    private AssetClass sectionClass;
    private AssetClass currentClass;

    SheetReader(Sheet sheet, Cells cells) {
        this.sheet = sheet;
        this.cells = cells;
    }

    List<DisclosureIssue> issues() {
        return issues;
    }

    /** Null when the sheet has no usable portfolio. The issues then say why. */
    PortfolioRecord read() {
        List<String> titles = new ArrayList<>();
        int header = findHeader(titles);
        if (header < 0) {
            return refuse(Reason.NO_HOLDINGS_TABLE, null);
        }
        if (sheet.getLastRowNum() > MOST_ROWS) {
            return refuse(Reason.TOO_MANY_ROWS, null);
        }
        columns = Columns.of(lowerCase(sheet.getRow(header)));
        if (columns == null) {
            return refuse(Reason.COLUMNS_UNCLEAR, cells.line(sheet.getRow(header)));
        }
        Set<LocalDate> days = TitleReader.days(titles);
        if (days.size() != 1) {
            return refuse(days.isEmpty() ? Reason.DATE_NOT_FOUND : Reason.DATE_AMBIGUOUS, String.join(" | ", titles));
        }
        for (int at = header + 1; at <= sheet.getLastRowNum(); at++) {
            Row row = sheet.getRow(at);
            if (row != null) {
                readRow(row);
            }
        }
        if (columns.value() != Columns.ABSENT && columns.rupeesPerUnit() == null) {
            issues.add(issue(null, Reason.VALUE_UNIT_UNKNOWN, cells.text(sheet.getRow(header), columns.value())));
        }
        useFractionsIfStated();
        return new PortfolioRecord(sheet.getSheetName(), titles.stream().map(TitleReader::schemeName).toList(),
                days.iterator().next(), statedTotal, List.copyOf(holdings));
    }

    /** Collects the texts above the header. Returns -1 when there is no header. */
    private int findHeader(List<String> titles) {
        for (int at = 0; at <= Math.min(LAST_HEADER_ROW, sheet.getLastRowNum()); at++) {
            Row row = sheet.getRow(at);
            if (Columns.isHeader(lowerCase(row))) {
                return at;
            }
            cells.texts(row).stream().filter(text -> !text.isEmpty()).forEach(titles::add);
        }
        return -1;
    }

    private void readRow(Row row) {
        String name = cells.statedText(row, columns.name());
        String isin = cells.statedText(row, columns.isin());
        String text = name == null ? "" : name.toLowerCase(Locale.ROOT);
        boolean hasFigures = cells.statedText(row, columns.quantity()) != null
                || cells.statedText(row, columns.value()) != null || cells.statedText(row, columns.weight()) != null;

        if (ended) {
            // Notes follow the total. Only lines that look like holdings are reported.
            if (isin != null && hasFigures) {
                issues.add(issue(row, Reason.LINE_AFTER_TOTAL, cells.line(row)));
            }
        } else if (isin == null && Headings.isGrandTotal(text)) {
            statedTotal = weight(row);
            ended = hasFigures;
        } else if (isin == null && Headings.isTotal(text)) {
            currentClass = null;
        } else if (isin == null && !hasFigures) {
            if (name != null) {
                startSection(name, text);
            }
        } else if (isin == null && name == null) {
            issues.add(issue(row, Reason.UNIDENTIFIED_LINE, cells.line(row)));
        } else {
            holdings.add(holding(row, name, isin, text));
        }
    }

    private void startSection(String name, String text) {
        section = name;
        if (!Headings.isSubsection(text)) {
            sectionClass = Headings.assetClass(text);
        }
        currentClass = sectionClass;
    }

    private HoldingRecord holding(Row row, String name, String isin, String text) {
        AssetClass assetClass = isin == null && Headings.isCashLine(text) ? AssetClass.CASH : currentClass;
        // Some fund houses list foreign shares among the Indian ones. The ISIN starts with the country.
        if (assetClass == AssetClass.EQUITY && isin != null && !isin.toUpperCase(Locale.ROOT).startsWith("IN")) {
            assetClass = AssetClass.FOREIGN_EQUITY;
        }
        // Many files have one column for both: the industry of a share, and the rating of a debt instrument.
        String industry = cells.statedText(row, columns.industry());
        String rating = cells.statedText(row, columns.rating());
        if (columns.industry() == columns.rating()) {
            boolean isRated = assetClass == AssetClass.DEBT || assetClass == AssetClass.MONEY_MARKET;
            industry = isRated ? null : industry;
            rating = isRated ? rating : null;
        }
        BigDecimal value = number(row, columns.value(), Reason.INVALID_VALUE);
        return new HoldingRecord(row.getRowNum() + 1, name, isin, assetClass, section, industry, rating,
                Cells.fitted(number(row, columns.quantity(), Reason.INVALID_QUANTITY), 6, LARGEST_NUMBER),
                value == null || columns.rupeesPerUnit() == null ? null
                        : Cells.fitted(value.multiply(columns.rupeesPerUnit()), 4, LARGEST_NUMBER),
                weight(row), cells.statedText(row, columns.weight()), cells.line(row));
    }

    /** Null for an empty cell. A text that is not a number, or a number too large to be true, is also reported. */
    private BigDecimal number(Row row, int column, Reason problem) {
        BigDecimal number = Cells.fitted(cells.number(row, column), 10, LARGEST_NUMBER);
        if (number == null && cells.statedText(row, column) != null) {
            issues.add(issue(row, problem, cells.line(row)));
        }
        return number;
    }

    /** As a fraction. A cell in percent format already holds one, and other numbers are taken as percent. */
    private BigDecimal weight(Row row) {
        BigDecimal number = cells.number(row, columns.weight());
        if (number == null) {
            return null;
        }
        boolean isFraction = Cells.hasPercentFormat(row, columns.weight());
        anyPercentFormat |= isFraction || cells.text(row, columns.weight()).contains("%");
        return Cells.fitted(isFraction ? number : number.divide(HUNDRED), 8, LARGEST_WEIGHT);
    }

    /**
     * Some files have plain fractions, such as 0.0801 for 8.01%. Read as percent, they add up to 1% instead of 100%,
     * and no complete portfolio does that. The lines are then read as fractions.
     */
    private void useFractionsIfStated() {
        BigDecimal total = holdings.stream().map(HoldingRecord::weight).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (anyPercentFormat || total.compareTo(new BigDecimal("0.0098")) < 0
                || total.compareTo(new BigDecimal("0.0102")) > 0) {
            return;
        }
        statedTotal = times100(statedTotal);
        holdings.replaceAll(line -> new HoldingRecord(line.row(), line.name(), line.statedIsin(), line.assetClass(),
                line.section(), line.industry(), line.rating(), line.quantity(), line.marketValue(),
                times100(line.weight()), line.weightText(), line.sourceText()));
    }

    private static BigDecimal times100(BigDecimal number) {
        return number == null ? null : number.multiply(HUNDRED);
    }

    private List<String> lowerCase(Row row) {
        return cells.texts(row).stream().map(text -> text.toLowerCase(Locale.ROOT)).toList();
    }

    private PortfolioRecord refuse(Reason reason, String source) {
        issues.add(issue(null, reason, source));
        return null;
    }

    private DisclosureIssue issue(Row row, Reason reason, String source) {
        return new DisclosureIssue(sheet.getSheetName(), row == null ? null : row.getRowNum() + 1, reason, source);
    }
}
