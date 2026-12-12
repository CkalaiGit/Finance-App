package com.cairedine.finance.app.macro.margindebt.infrastructure.finra;

import com.cairedine.finance.app.macro.margindebt.domain.model.MonthlyDebt;
import com.cairedine.finance.app.macro.margindebt.domain.port.out.IFinraMarginDebtPort;
import com.cairedine.finance.app.macro.margindebt.infrastructure.config.MarginDebtProperties;
import com.cairedine.finance.app.macro.margindebt.infrastructure.http.SourceHttp;
import com.cairedine.finance.app.shared.exceptions.ExternalSourceException;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Fichier xlsx margin-statistics de la FINRA : une ligne par mois, montants en millions de dollars.
 */
@Component
@RequiredArgsConstructor
class FinraXlsxAdapter implements IFinraMarginDebtPort {

    static final String DEBT_COLUMN = "debit balances in customers' securities margin accounts";
    private static final int HEADER_SEARCH_ROWS = 40;
    private static final int MAX_BYTES = 20 * 1_048_576;
    private static final double MILLIONS_PER_BILLION = 1000;
    private static final Pattern MONTH = Pattern.compile("\\d{4}-\\d{2}");

    private final RestClient marginDebtRestClient;
    private final MarginDebtProperties properties;

    @Override
    public List<MonthlyDebt> fetchMonthlyDebts() {
        return parse(SourceHttp.download(marginDebtRestClient, properties.finraUrl(), MAX_BYTES, properties.readTimeout()));
    }

    static List<MonthlyDebt> parse(byte[] xlsx) {
        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            for (Sheet sheet : workbook) {
                Optional<Cell> header = findDebtHeader(sheet);
                if (header.isPresent()) {
                    return readRows(sheet, header.get());
                }
            }
        } catch (IOException | RuntimeException ex) {
            throw new ExternalSourceException("Fichier xlsx FINRA illisible");
        }
        throw new ExternalSourceException("Colonne de dette sur marge introuvable dans le fichier FINRA");
    }

    private static Optional<Cell> findDebtHeader(Sheet sheet) {
        for (int index = 0; index < HEADER_SEARCH_ROWS; index++) {
            Row row = sheet.getRow(index);
            if (row == null) {
                continue;
            }
            for (Cell cell : row) {
                if (cell.getCellType() == CellType.STRING && normalize(cell.getStringCellValue()).contains(DEBT_COLUMN)) {
                    return Optional.of(cell);
                }
            }
        }
        return Optional.empty();
    }

    /** Le mois est dans la première colonne. Les lignes sans mois ou sans montant (notes) sont ignorées. */
    private static List<MonthlyDebt> readRows(Sheet sheet, Cell header) {
        List<MonthlyDebt> debts = new ArrayList<>();
        for (int index = header.getRowIndex() + 1; index <= sheet.getLastRowNum(); index++) {
            Row row = sheet.getRow(index);
            if (row == null) {
                continue;
            }
            YearMonth month = month(row.getCell(0));
            Double millions = amount(row.getCell(header.getColumnIndex()));
            if (month != null && millions != null) {
                debts.add(new MonthlyDebt(month, millions / MILLIONS_PER_BILLION));
            }
        }
        return debts;
    }

    private static YearMonth month(Cell cell) {
        if (cell == null) {
            return null;
        }
        if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            return YearMonth.from(cell.getLocalDateTimeCellValue());
        }
        if (cell.getCellType() != CellType.STRING) {
            return null;
        }
        String text = cell.getStringCellValue().strip();
        return MONTH.matcher(text).matches() ? YearMonth.parse(text) : null;
    }

    private static Double amount(Cell cell) {
        return cell != null && cell.getCellType() == CellType.NUMERIC ? cell.getNumericCellValue() : null;
    }

    private static String normalize(String text) {
        return text.replace('’', '\'').replaceAll("\\s+", " ").strip().toLowerCase(Locale.ROOT);
    }
}
