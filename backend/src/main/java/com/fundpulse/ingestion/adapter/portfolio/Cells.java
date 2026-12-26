package com.fundpulse.ingestion.adapter.portfolio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;

/** Reads single cells. Formulas are not calculated: the result that the fund house saved is used. */
final class Cells {

    private static final Pattern NUMBER = Pattern.compile("[-+]?(\\d+(\\.\\d*)?|\\.\\d+)");
    private static final Pattern NOTHING = Pattern.compile("|-+|nil|n\\.?\\s?a\\.?|not applicable|#n/a");
    private static final int LONGEST_TEXT = 1000;

    private final DataFormatter formatter = new DataFormatter(Locale.ENGLISH);

    Cells() {
        formatter.setUseCachedValuesForFormulaCells(true);
    }

    /** As displayed, in one line. Empty when there is nothing. Dates are written out, such as "30-Nov-2026". */
    String text(Row row, int column) {
        Cell cell = row == null || column < 0 ? null : row.getCell(column);
        if (cell == null) {
            return "";
        }
        if (type(cell) == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            return cell.getLocalDateTimeCellValue().toLocalDate()
                    .format(DateTimeFormatter.ofPattern("dd-MMM-uuuu", Locale.ENGLISH));
        }
        // PostgreSQL cannot store NUL.
        String text = formatter.formatCellValue(cell).replace("\0", "").replaceAll("[\\s\\u00A0]+", " ").strip();
        return text.length() <= LONGEST_TEXT ? text : text.substring(0, LONGEST_TEXT);
    }

    /** Like {@link #text}, but null for an empty cell and for words such as "NIL" and "N.A.". */
    String statedText(Row row, int column) {
        String text = text(row, column);
        return NOTHING.matcher(text.toLowerCase(Locale.ROOT)).matches() ? null : text;
    }

    List<String> texts(Row row) {
        return row == null ? List.of()
                : IntStream.range(0, Math.max(0, row.getLastCellNum())).mapToObj(at -> text(row, at)).toList();
    }

    String line(Row row) {
        String line = texts(row).stream().collect(Collectors.joining(" | "));
        return line.length() <= LONGEST_TEXT ? line : line.substring(0, LONGEST_TEXT);
    }

    /** The number in a cell, with its full precision, or null when there is none. Brackets mean a negative number. */
    BigDecimal number(Row row, int column) {
        Cell cell = row == null || column < 0 ? null : row.getCell(column);
        if (cell == null) {
            return null;
        }
        if (type(cell) == CellType.NUMERIC) {
            return DateUtil.isCellDateFormatted(cell) ? null : BigDecimal.valueOf(cell.getNumericCellValue());
        }
        String text = text(row, column).replaceAll("[, %]", "");
        boolean negative = text.startsWith("(") && text.endsWith(")");
        String digits = negative ? text.substring(1, text.length() - 1) : text;
        if (!NUMBER.matcher(digits).matches()) {
            return null;
        }
        BigDecimal number = new BigDecimal(digits);
        return negative ? number.negate() : number;
    }

    /** Whether the cell's number is displayed as a percentage. Its value is then a fraction. */
    static boolean hasPercentFormat(Row row, int column) {
        Cell cell = row.getCell(column);
        return cell != null && type(cell) == CellType.NUMERIC && Stream.ofNullable(cell.getCellStyle())
                .map(style -> style.getDataFormatString()).anyMatch(format -> format != null && format.contains("%"));
    }

    /** Null when the number is too large to be stored, which can only be a mistake. */
    static BigDecimal fitted(BigDecimal number, int scale, BigDecimal limit) {
        return number == null || number.abs().compareTo(limit) > 0 ? null
                : number.setScale(scale, RoundingMode.HALF_EVEN);
    }

    private static CellType type(Cell cell) {
        return cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
    }
}
