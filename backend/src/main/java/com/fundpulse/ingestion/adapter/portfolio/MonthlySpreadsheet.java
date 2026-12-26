package com.fundpulse.ingestion.adapter.portfolio;

import com.fundpulse.holdings.api.DisclosureIssue;
import com.fundpulse.holdings.api.DisclosureIssue.Reason;
import com.fundpulse.holdings.api.PortfolioRecord;
import com.fundpulse.ingestion.source.PortfolioFormat;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.SheetVisibility;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Component;

/**
 * The usual form of a monthly portfolio: an .xls or .xlsx file with one scheme in each sheet, and columns for the
 * instrument, ISIN, industry or rating, quantity, market value and share of net assets. Columns are found by their
 * headings, so their order does not matter. It was written without a real file, see docs/DATA_SOURCES.md.
 */
@Component
class MonthlySpreadsheet implements PortfolioFormat {

    /** An .xlsx file is a ZIP archive. This limits what a small upload can unpack to. */
    private static final long LARGEST_ENTRY = 100L * 1024 * 1024;

    MonthlySpreadsheet() {
        ZipSecureFile.setMaxEntrySize(LARGEST_ENTRY);
    }

    @Override
    public String code() {
        return "MONTHLY_SPREADSHEET";
    }

    @Override
    public PortfolioFile read(byte[] content) {
        List<PortfolioRecord> portfolios = new ArrayList<>();
        List<DisclosureIssue> issues = new ArrayList<>();
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(content))) {
            Cells cells = new Cells();
            for (int at = 0; at < workbook.getNumberOfSheets(); at++) {
                Sheet sheet = workbook.getSheetAt(at);
                if (workbook.getSheetVisibility(at) != SheetVisibility.VISIBLE) {
                    // It may hold figures of another month that the fund house did not mean to publish.
                    issues.add(new DisclosureIssue(sheet.getSheetName(), null, Reason.HIDDEN_SHEET, null));
                    continue;
                }
                SheetReader reader = new SheetReader(sheet, cells);
                PortfolioRecord portfolio = reader.read();
                if (portfolio != null) {
                    portfolios.add(portfolio);
                }
                issues.addAll(reader.issues());
            }
        } catch (IOException | RuntimeException e) {
            // The library reports damaged, protected and foreign files with many kinds of exceptions.
            throw new UnreadableFileException(
                    "The file could not be read as an .xls or .xlsx spreadsheet. It may be damaged or protected.", e);
        }
        return new PortfolioFile(portfolios, issues);
    }
}
