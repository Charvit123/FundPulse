package com.fundpulse.ingestion.adapter.portfolio;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/** Builds spreadsheets in the usual form of a monthly portfolio. Every company, fund and figure is invented. */
public final class PortfolioFiles {

    public static final String BANK = "INE000X01014";
    public static final String SOFTWARE = "INE000X01022";
    public static final String BOND = "INE000X07011";

    static final Object[] HEADER = {"Name of the Instrument", "ISIN", "Industry / Rating", "Quantity",
            "Market/Fair Value\n(Rs. in Lakhs)", "% to Net\nAssets"};

    private PortfolioFiles() {
    }

    /** A number in percent format. Percent(8.01) is stored as 0.0801 and displayed as 8.01%. */
    public record Percent(double value) {
    }

    public record SheetContent(String name, List<Object[]> rows, boolean hidden) {
    }

    public static Object[] row(Object... cells) {
        return cells;
    }

    public static SheetContent sheet(String name, Object[]... rows) {
        return new SheetContent(name, Arrays.asList(rows), false);
    }

    /** Two shares, a bond and cash, which add up to 100%. */
    public static SheetContent portfolio(String sheet, String title, String day) {
        return portfolio(sheet, title, day, 50.25, 30);
    }

    public static SheetContent portfolio(String sheet, String title, String day, double bank, double software) {
        return sheet(sheet,
                row(title),
                row("Monthly Portfolio Statement as on " + day),
                HEADER,
                row("Equity & Equity related"),
                row("(a) Listed / awaiting listing on Stock Exchanges"),
                row("Demo Bank Limited", BANK, "Banks", 100000, 5025.5, new Percent(bank)),
                row("Demo Software Limited", SOFTWARE, "IT - Software", 50000.0, 3000, new Percent(software)),
                row("Sub Total", null, null, null, 8025.5, new Percent(bank + software)),
                row("(b) Unlisted", null, null, null, "NIL", "NIL"),
                row("Total", null, null, null, 8025.5, new Percent(bank + software)),
                row("Debt Instruments"),
                row("7.5% Demo Bond 2030", BOND, "DEMO AAA", 100, 1000, new Percent(10)),
                row("Total", null, null, null, 1000, new Percent(10)),
                row("TREPS", null, null, null, 1050, new Percent(10.5)),
                row("Net Receivables / (Payables)", null, null, null, -75.25, new Percent(-0.75)),
                row("GRAND TOTAL", null, null, null, 10000.25, new Percent(bank + software + 19.75)),
                row("^ Less than 0.01%"));
    }

    /** The sheet with one more line after the bond, before the grand total. */
    public static SheetContent with(SheetContent sheet, Object[]... lines) {
        List<Object[]> rows = new ArrayList<>(sheet.rows());
        rows.addAll(12, Arrays.asList(lines));
        return new SheetContent(sheet.name(), rows, sheet.hidden());
    }

    public static SheetContent hidden(SheetContent sheet) {
        return new SheetContent(sheet.name(), sheet.rows(), true);
    }

    public static byte[] xlsx(SheetContent... sheets) {
        return write(new XSSFWorkbook(), sheets);
    }

    static byte[] xls(SheetContent... sheets) {
        return write(new HSSFWorkbook(), sheets);
    }

    private static byte[] write(Workbook workbook, SheetContent... sheets) {
        try (workbook; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle percent = workbook.createCellStyle();
            percent.setDataFormat(workbook.createDataFormat().getFormat("0.00%"));
            CellStyle date = workbook.createCellStyle();
            date.setDataFormat(workbook.createDataFormat().getFormat("dd/mm/yyyy"));
            for (int at = 0; at < sheets.length; at++) {
                var sheet = workbook.createSheet(sheets[at].name());
                List<Object[]> rows = sheets[at].rows();
                for (int rowAt = 0; rowAt < rows.size(); rowAt++) {
                    Row row = sheet.createRow(rowAt);
                    for (int column = 0; column < rows.get(rowAt).length; column++) {
                        set(row.createCell(column), rows.get(rowAt)[column], percent, date);
                    }
                }
                workbook.setSheetHidden(at, sheets[at].hidden());
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void set(Cell cell, Object value, CellStyle percent, CellStyle date) {
        switch (value) {
            case null -> { }
            case Percent number -> {
                cell.setCellValue(number.value() / 100);
                cell.setCellStyle(percent);
            }
            case Number number -> cell.setCellValue(number.doubleValue());
            case LocalDate day -> {
                cell.setCellValue(day);
                cell.setCellStyle(date);
            }
            default -> cell.setCellValue(value.toString());
        }
    }
}
