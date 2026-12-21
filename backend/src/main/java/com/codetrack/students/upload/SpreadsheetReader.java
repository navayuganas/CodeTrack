package com.codetrack.students.upload;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringReader;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.apache.poi.openxml4j.exceptions.InvalidFormatException;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.openxml4j.opc.PackageAccess;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import com.codetrack.students.upload.WorkbookSnapshot.SheetData;
import com.codetrack.students.upload.WorkbookSnapshot.SheetRow;
import com.opencsv.CSVReader;
import com.opencsv.CSVReaderBuilder;
import com.opencsv.exceptions.CsvValidationException;

@Component
public class SpreadsheetReader {

	private static final byte[] ZIP_MAGIC = new byte[] { 0x50, 0x4B, 0x03, 0x04 };
	private static final byte[] PDF_MAGIC = new byte[] { 0x25, 0x50, 0x44, 0x46 };
	private static final byte[] OLE2_MAGIC = new byte[] { (byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0 };

	private final UploadProperties properties;

	public SpreadsheetReader(UploadProperties properties) {
		this.properties = properties;
	}

	public WorkbookSnapshot readWorkbook(MultipartFile file) {
		if (file == null || file.isEmpty()) {
			throw new SpreadsheetUploadException(HttpStatus.BAD_REQUEST, "Please select a non-empty CSV or XLSX file.");
		}

		long size = file.getSize();
		if (size > properties.maxFileSizeBytes()) {
			throw new SpreadsheetUploadException(
					HttpStatus.PAYLOAD_TOO_LARGE,
					"File size exceeds the maximum allowed limit of " + formatMegabytes(properties.maxFileSizeBytes()) + ".");
		}

		String originalName = sanitizeFileName(file.getOriginalFilename());
		SpreadsheetFileType fileType = detectFileType(originalName);

		byte[] bytes;
		try {
			bytes = file.getBytes();
		} catch (IOException ex) {
			throw new SpreadsheetUploadException(HttpStatus.BAD_REQUEST, "Could not read the uploaded file.", ex);
		}

		if (bytes.length == 0) {
			throw new SpreadsheetUploadException(HttpStatus.BAD_REQUEST, "Uploaded file is empty.");
		}
		if (bytes.length > properties.maxFileSizeBytes()) {
			throw new SpreadsheetUploadException(
					HttpStatus.PAYLOAD_TOO_LARGE,
					"File size exceeds the maximum allowed limit of " + formatMegabytes(properties.maxFileSizeBytes()) + ".");
		}

		return switch (fileType) {
			case CSV -> readCsv(originalName, bytes.length, bytes);
			case XLSX -> readXlsx(originalName, bytes.length, bytes);
		};
	}

	private WorkbookSnapshot readCsv(String fileName, long fileSizeBytes, byte[] bytes) {
		validateCsvContent(bytes);
		String text = decodeCsvText(bytes);
		if (text.startsWith("\uFEFF")) {
			text = text.substring(1);
		}

		List<SheetRow> rows = new ArrayList<>();
		List<String> fileWarnings = new ArrayList<>();
		int maxCols = 0;

		try (CSVReader reader = new CSVReaderBuilder(new StringReader(text)).build()) {
			String[] rawLine;
			int physicalRow = 0;
			int nonEmptyCount = 0;

			while ((rawLine = reader.readNext()) != null) {
				physicalRow++;
				if (isBlankArray(rawLine)) {
					continue;
				}
				nonEmptyCount++;
				if (nonEmptyCount > properties.maxRows() + 100) {
					throw new SpreadsheetUploadException(
							HttpStatus.BAD_REQUEST,
							"Spreadsheet exceeds the maximum allowed row limit of " + properties.maxRows() + " rows.");
				}

				List<String> values = new ArrayList<>(rawLine.length);
				for (String cell : rawLine) {
					values.add(cell == null ? "" : cell.replace("\uFEFF", "").trim());
				}
				maxCols = Math.max(maxCols, values.size());
				rows.add(new SheetRow(physicalRow, values));
			}
		} catch (CsvValidationException ex) {
			throw new SpreadsheetUploadException(
					HttpStatus.BAD_REQUEST,
					"Invalid CSV formatting: " + ex.getMessage(),
					ex);
		} catch (IOException ex) {
			throw new SpreadsheetUploadException(HttpStatus.BAD_REQUEST, "Could not parse the CSV file.", ex);
		}

		if (rows.isEmpty()) {
			throw new SpreadsheetUploadException(HttpStatus.BAD_REQUEST, "The CSV file does not contain any readable rows.");
		}

		// Pad all rows to consistent column width so column indexes never shift.
		List<SheetRow> padded = new ArrayList<>(rows.size());
		for (SheetRow row : rows) {
			if (row.values().size() < maxCols) {
				List<String> copy = new ArrayList<>(row.values());
				while (copy.size() < maxCols) {
					copy.add("");
				}
				padded.add(new SheetRow(row.rowNumber(), copy));
			} else {
				padded.add(row);
			}
		}

		SheetData csvSheet = new SheetData(0, "CSV", padded.getLast().rowNumber(), maxCols, padded, Set.of());
		return new WorkbookSnapshot(fileName, fileSizeBytes, SpreadsheetFileType.CSV, List.of(csvSheet), fileWarnings);
	}

	private WorkbookSnapshot readXlsx(String fileName, long fileSizeBytes, byte[] bytes) {
		validateXlsxStructure(bytes);

		Path tempFile = null;
		try {
			tempFile = Files.createTempFile("codetrack-upload-", ".xlsx");
			Files.write(tempFile, bytes);

			try (OPCPackage pkg = OPCPackage.open(tempFile.toFile(), PackageAccess.READ);
					XSSFWorkbook workbook = new XSSFWorkbook(pkg)) {

				if (workbook.getNumberOfSheets() == 0) {
					throw new SpreadsheetUploadException(HttpStatus.BAD_REQUEST, "The XLSX workbook contains no sheets.");
				}

				DataFormatter formatter = new DataFormatter(Locale.ROOT);
				FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
				List<SheetData> sheets = new ArrayList<>(workbook.getNumberOfSheets());
				List<String> fileWarnings = new ArrayList<>();

				for (int s = 0; s < workbook.getNumberOfSheets(); s++) {
					Sheet sheet = workbook.getSheetAt(s);
					if (sheet == null) {
						continue;
					}
					sheets.add(extractSheet(s, sheet, formatter, evaluator));
				}

				boolean anyNonEmpty = sheets.stream().anyMatch(sheet -> !sheet.rows().isEmpty());
				if (!anyNonEmpty) {
					throw new SpreadsheetUploadException(HttpStatus.BAD_REQUEST, "The XLSX workbook contains no readable data.");
				}

				return new WorkbookSnapshot(fileName, fileSizeBytes, SpreadsheetFileType.XLSX, sheets, fileWarnings);
			}
		} catch (SpreadsheetUploadException ex) {
			throw ex;
		} catch (InvalidFormatException | IllegalArgumentException ex) {
			throw new SpreadsheetUploadException(
					HttpStatus.BAD_REQUEST,
					"Invalid or corrupted XLSX file. Please re-save it as a standard .xlsx workbook.",
					ex);
		} catch (IOException ex) {
			throw new SpreadsheetUploadException(
					HttpStatus.BAD_REQUEST,
					"Could not parse the XLSX file. Please verify it is a valid Excel workbook.",
					ex);
		} finally {
			if (tempFile != null) {
				try {
					Files.deleteIfExists(tempFile);
				} catch (IOException ignored) {
					// Best-effort cleanup for temporary upload file.
				}
			}
		}
	}

	private SheetData extractSheet(int index, Sheet sheet, DataFormatter formatter, FormulaEvaluator evaluator) {
		Set<Integer> bannerRows = new HashSet<>();
		int maxMergedCol = 0;
		for (CellRangeAddress region : sheet.getMergedRegions()) {
			maxMergedCol = Math.max(maxMergedCol, region.getLastColumn() + 1);
			if (region.getLastColumn() - region.getFirstColumn() >= 1) {
				for (int r = region.getFirstRow(); r <= region.getLastRow(); r++) {
					bannerRows.add(r + 1);
				}
			}
		}

		List<SheetRow> rows = new ArrayList<>();
		int maxCols = maxMergedCol;
		int firstRow = sheet.getFirstRowNum();
		int lastRow = sheet.getLastRowNum();
		int nonEmptyCount = 0;

		if (sheet.getPhysicalNumberOfRows() > 0) {
			for (int r = firstRow; r <= lastRow; r++) {
				Row row = sheet.getRow(r);
				if (row == null || row.getLastCellNum() <= 0) {
					continue;
				}
				int cellLimit = row.getLastCellNum();
				List<String> values = new ArrayList<>(cellLimit);
				boolean hasContent = false;
				for (int c = 0; c < cellLimit; c++) {
					String val = readCellValue(row.getCell(c), formatter, evaluator);
					if (!val.isEmpty()) {
						hasContent = true;
					}
					values.add(val);
				}
				if (!hasContent) {
					continue;
				}
				nonEmptyCount++;
				if (nonEmptyCount > properties.maxRows() + 200) {
					throw new SpreadsheetUploadException(
							HttpStatus.BAD_REQUEST,
							"Worksheet \"" + sheet.getSheetName() + "\" exceeds the maximum allowed row limit of "
									+ properties.maxRows() + " rows.");
				}
				maxCols = Math.max(maxCols, lastNonBlankIndex(values) + 1);
				rows.add(new SheetRow(r + 1, values));
			}
		}

		// Pad rows to maxCols so column indices remain stable across every row in the sheet.
		List<SheetRow> padded = new ArrayList<>(rows.size());
		for (SheetRow row : rows) {
			List<String> copy = new ArrayList<>(maxCols);
			for (int c = 0; c < maxCols; c++) {
				copy.add(c < row.values().size() ? row.values().get(c) : "");
			}
			padded.add(new SheetRow(row.rowNumber(), copy));
		}

		int totalRows = sheet.getPhysicalNumberOfRows() > 0 ? Math.max(0, lastRow + 1) : 0;
		return new SheetData(index, sheet.getSheetName(), totalRows, maxCols, padded, bannerRows);
	}

	private static String readCellValue(Cell cell, DataFormatter formatter, FormulaEvaluator evaluator) {
		if (cell == null) {
			return "";
		}
		CellType type = cell.getCellType();
		if (type == CellType.FORMULA) {
			return readFormulaValue(cell, formatter, evaluator);
		}
		if (type == CellType.NUMERIC) {
			return formatNumericCell(cell, cell.getNumericCellValue(), formatter);
		}
		if (type == CellType.STRING) {
			return cell.getStringCellValue().replace("\uFEFF", "").trim();
		}
		if (type == CellType.BOOLEAN) {
			return Boolean.toString(cell.getBooleanCellValue());
		}
		if (type == CellType.BLANK || type == CellType.ERROR) {
			return "";
		}
		return formatter.formatCellValue(cell).trim();
	}

	private static String readFormulaValue(Cell cell, DataFormatter formatter, FormulaEvaluator evaluator) {
		CellType cached = cell.getCachedFormulaResultType();
		if (cached == CellType.STRING) {
			return cell.getStringCellValue().replace("\uFEFF", "").trim();
		}
		if (cached == CellType.NUMERIC) {
			return formatNumericCell(cell, cell.getNumericCellValue(), formatter);
		}
		if (cached == CellType.BOOLEAN) {
			return Boolean.toString(cell.getBooleanCellValue());
		}
		// Fallback to evaluating safe in-workbook formulas when no cached result exists.
		try {
			var evaluated = evaluator.evaluate(cell);
			if (evaluated == null) {
				return "";
			}
			return switch (evaluated.getCellType()) {
				case STRING -> evaluated.getStringValue().replace("\uFEFF", "").trim();
				case NUMERIC -> formatNumericCell(cell, evaluated.getNumberValue(), formatter);
				case BOOLEAN -> Boolean.toString(evaluated.getBooleanValue());
				default -> "";
			};
		} catch (RuntimeException ex) {
			return "";
		}
	}

	private static String formatNumericCell(Cell cell, double numericValue, DataFormatter formatter) {
		if (DateUtil.isCellDateFormatted(cell)) {
			return formatter.formatCellValue(cell).trim();
		}
		String formatString = cell.getCellStyle() != null ? cell.getCellStyle().getDataFormatString() : null;
		// Preserve explicit leading-zero custom formats (e.g. "000000").
		if (formatString != null && formatString.matches("^0+$")) {
			return formatter.formatRawCellContents(
					numericValue,
					cell.getCellStyle().getDataFormat(),
					formatString).trim();
		}
		// Prevent integer IDs/registration numbers from turning into scientific notation (e.g. 2.21011E+11).
		if (Double.isFinite(numericValue) && Math.rint(numericValue) == numericValue) {
			return BigDecimal.valueOf(numericValue).stripTrailingZeros().toPlainString();
		}
		return formatter.formatRawCellContents(
				numericValue,
				cell.getCellStyle() != null ? cell.getCellStyle().getDataFormat() : 0,
				formatString).trim();
	}

	private static void validateCsvContent(byte[] bytes) {
		if (startsWith(bytes, ZIP_MAGIC)) {
			throw new SpreadsheetUploadException(
					HttpStatus.BAD_REQUEST,
					"This file appears to be an XLSX/ZIP archive, not a CSV file. Please upload it with the .xlsx extension.");
		}
		if (startsWith(bytes, OLE2_MAGIC)) {
			throw new SpreadsheetUploadException(
					HttpStatus.UNSUPPORTED_MEDIA_TYPE,
					"Legacy binary Excel (.xls) content is not supported. Please convert it to .xlsx or .csv.");
		}
		if (startsWith(bytes, PDF_MAGIC)) {
			throw new SpreadsheetUploadException(
					HttpStatus.BAD_REQUEST,
					"PDF content cannot be parsed as a CSV file.");
		}
		int checkLimit = Math.min(bytes.length, 8192);
		for (int i = 0; i < checkLimit; i++) {
			if (bytes[i] == 0) {
				throw new SpreadsheetUploadException(
						HttpStatus.BAD_REQUEST,
						"The uploaded CSV file contains binary data and cannot be read as text.");
			}
		}
	}

	private static String decodeCsvText(byte[] bytes) {
		try {
			return StandardCharsets.UTF_8.newDecoder()
					.onMalformedInput(CodingErrorAction.REPORT)
					.onUnmappableCharacter(CodingErrorAction.REPORT)
					.decode(ByteBuffer.wrap(bytes))
					.toString();
		} catch (CharacterCodingException ex) {
			return new String(bytes, StandardCharsets.ISO_8859_1);
		}
	}

	private static void validateXlsxStructure(byte[] bytes) {
		if (startsWith(bytes, OLE2_MAGIC)) {
			throw new SpreadsheetUploadException(
					HttpStatus.UNSUPPORTED_MEDIA_TYPE,
					"Legacy .xls files are not supported. Please save the workbook as .xlsx or .csv.");
		}
		if (!startsWith(bytes, ZIP_MAGIC)) {
			throw new SpreadsheetUploadException(
					HttpStatus.BAD_REQUEST,
					"The uploaded file is not a valid XLSX workbook.");
		}

		boolean hasWorkbookXml = false;
		boolean hasContentTypes = false;
		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
			ZipEntry entry;
			while ((entry = zip.getNextEntry()) != null) {
				String name = entry.getName();
				if ("xl/workbook.xml".equals(name)) {
					hasWorkbookXml = true;
				} else if ("[Content_Types].xml".equals(name)) {
					hasContentTypes = true;
				}
				if (hasWorkbookXml && hasContentTypes) {
					break;
				}
			}
		} catch (IOException ex) {
			throw new SpreadsheetUploadException(
					HttpStatus.BAD_REQUEST,
					"The uploaded XLSX archive is corrupted or unreadable.",
					ex);
		}

		if (!hasWorkbookXml || !hasContentTypes) {
			throw new SpreadsheetUploadException(
					HttpStatus.BAD_REQUEST,
					"The uploaded file does not contain a valid Excel (.xlsx) workbook structure.");
		}
	}

	private static SpreadsheetFileType detectFileType(String fileName) {
		String lower = fileName.toLowerCase(Locale.ROOT);
		if (lower.endsWith(".csv")) {
			return SpreadsheetFileType.CSV;
		}
		if (lower.endsWith(".xlsx")) {
			return SpreadsheetFileType.XLSX;
		}
		throw new SpreadsheetUploadException(
				HttpStatus.UNSUPPORTED_MEDIA_TYPE,
				"Unsupported file type. Only .csv and .xlsx files are accepted.");
	}

	private static String sanitizeFileName(String raw) {
		if (raw == null || raw.isBlank()) {
			throw new SpreadsheetUploadException(HttpStatus.BAD_REQUEST, "Uploaded file must have a valid filename.");
		}
		String stripped = raw.replace('\\', '/');
		int lastSlash = stripped.lastIndexOf('/');
		return lastSlash >= 0 ? stripped.substring(lastSlash + 1) : stripped;
	}

	private static boolean startsWith(byte[] data, byte[] prefix) {
		if (data.length < prefix.length) {
			return false;
		}
		return Arrays.equals(Arrays.copyOfRange(data, 0, prefix.length), prefix);
	}

	private static boolean isBlankArray(String[] line) {
		for (String value : line) {
			if (value != null && !value.replace("\uFEFF", "").trim().isEmpty()) {
				return false;
			}
		}
		return true;
	}

	private static int lastNonBlankIndex(List<String> values) {
		for (int i = values.size() - 1; i >= 0; i--) {
			if (!values.get(i).isEmpty()) {
				return i;
			}
		}
		return -1;
	}

	private static String formatMegabytes(long bytes) {
		double mb = bytes / (1024.0 * 1024.0);
		return mb == Math.rint(mb) ? ((long) mb) + " MB" : String.format(Locale.ROOT, "%.1f MB", mb);
	}
}
