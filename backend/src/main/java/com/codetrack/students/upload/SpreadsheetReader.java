package com.codetrack.students.upload;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.apache.poi.openxml4j.exceptions.InvalidFormatException;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.openxml4j.opc.PackageAccess;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import com.codetrack.students.upload.ParsedSpreadsheet.RawRow;
import com.codetrack.students.upload.SpreadsheetPreviewResponse.SpreadsheetColumn;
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

	public ParsedSpreadsheet read(MultipartFile file) {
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

	private ParsedSpreadsheet readCsv(String fileName, long fileSizeBytes, byte[] bytes) {
		validateCsvContent(bytes);
		String text = decodeCsvText(bytes);
		if (text.startsWith("\uFEFF")) {
			text = text.substring(1);
		}

		List<SpreadsheetColumn> headers = new ArrayList<>();
		List<RawRow> rows = new ArrayList<>();
		List<String> fileWarnings = new ArrayList<>();

		try (CSVReader reader = new CSVReaderBuilder(new StringReader(text)).build()) {
			String[] rawLine;
			int physicalRow = 0;
			int columnCount = 0;

			while ((rawLine = reader.readNext()) != null) {
				physicalRow++;
				if (isBlankArray(rawLine)) {
					continue;
				}

				if (headers.isEmpty()) {
					columnCount = rawLine.length;
					for (int i = 0; i < columnCount; i++) {
						String label = rawLine[i] == null ? "" : rawLine[i].replace("\uFEFF", "").trim();
						headers.add(new SpreadsheetColumn(i, label.isEmpty() ? "Column " + (i + 1) : label));
					}
					continue;
				}

				if (rows.size() >= properties.maxRows()) {
					throw new SpreadsheetUploadException(
							HttpStatus.BAD_REQUEST,
							"Spreadsheet exceeds the maximum allowed row limit of " + properties.maxRows() + " students.");
				}

				if (rawLine.length > columnCount) {
					fileWarnings.add("Row " + physicalRow + " has " + rawLine.length
							+ " values, which is more than the " + columnCount + " header columns. Extra values were ignored.");
				}

				List<String> values = new ArrayList<>(columnCount);
				for (int i = 0; i < columnCount; i++) {
					String cell = i < rawLine.length && rawLine[i] != null ? rawLine[i].trim() : "";
					values.add(cell);
				}
				rows.add(new RawRow(physicalRow, values));
			}
		} catch (CsvValidationException ex) {
			throw new SpreadsheetUploadException(
					HttpStatus.BAD_REQUEST,
					"Invalid CSV formatting: " + ex.getMessage(),
					ex);
		} catch (IOException ex) {
			throw new SpreadsheetUploadException(HttpStatus.BAD_REQUEST, "Could not parse the CSV file.", ex);
		}

		if (headers.isEmpty()) {
			throw new SpreadsheetUploadException(HttpStatus.BAD_REQUEST, "The CSV file does not contain any header row.");
		}

		return new ParsedSpreadsheet(fileName, fileSizeBytes, SpreadsheetFileType.CSV, null, headers, rows, fileWarnings);
	}

	private ParsedSpreadsheet readXlsx(String fileName, long fileSizeBytes, byte[] bytes) {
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

				List<String> fileWarnings = new ArrayList<>();
				if (workbook.getNumberOfSheets() > 1) {
					fileWarnings.add("Workbook contains " + workbook.getNumberOfSheets()
							+ " sheets. Only the first non-empty sheet was read.");
				}

				Sheet sheet = findFirstNonEmptySheet(workbook);
				if (sheet == null) {
					throw new SpreadsheetUploadException(HttpStatus.BAD_REQUEST, "The XLSX workbook contains no readable data.");
				}

				DataFormatter formatter = new DataFormatter(Locale.ROOT);
				List<SpreadsheetColumn> headers = new ArrayList<>();
				List<RawRow> rows = new ArrayList<>();
				int columnCount = 0;

				int firstRowNum = sheet.getFirstRowNum();
				int lastRowNum = sheet.getLastRowNum();

				for (int rowIndex = firstRowNum; rowIndex <= lastRowNum; rowIndex++) {
					Row row = sheet.getRow(rowIndex);
					if (row == null) {
						continue;
					}

					int maxCell = Math.max(columnCount, Math.max(0, row.getLastCellNum()));
					if (maxCell == 0) {
						continue;
					}

					List<String> rawValues = new ArrayList<>(maxCell);
					boolean hasContent = false;
					for (int col = 0; col < maxCell; col++) {
						String value = readCellValue(row.getCell(col), formatter);
						if (!value.isEmpty()) {
							hasContent = true;
						}
						rawValues.add(value);
					}

					if (!hasContent) {
						continue;
					}

					if (headers.isEmpty()) {
						int lastNonBlank = lastNonBlankIndex(rawValues);
						columnCount = lastNonBlank + 1;
						for (int col = 0; col < columnCount; col++) {
							String label = rawValues.get(col).replace("\uFEFF", "").trim();
							headers.add(new SpreadsheetColumn(col, label.isEmpty() ? "Column " + (col + 1) : label));
						}
						continue;
					}

					if (rows.size() >= properties.maxRows()) {
						throw new SpreadsheetUploadException(
								HttpStatus.BAD_REQUEST,
								"Spreadsheet exceeds the maximum allowed row limit of " + properties.maxRows() + " students.");
					}

					if (lastNonBlankIndex(rawValues) >= columnCount) {
						fileWarnings.add("Row " + (rowIndex + 1)
								+ " contains values beyond the header columns. Extra values were ignored.");
					}

					List<String> normalized = new ArrayList<>(columnCount);
					for (int col = 0; col < columnCount; col++) {
						normalized.add(col < rawValues.size() ? rawValues.get(col) : "");
					}
					rows.add(new RawRow(rowIndex + 1, normalized));
				}

				if (headers.isEmpty()) {
					throw new SpreadsheetUploadException(
							HttpStatus.BAD_REQUEST,
							"The XLSX sheet \"" + sheet.getSheetName() + "\" does not contain a header row.");
				}

				return new ParsedSpreadsheet(
						fileName,
						fileSizeBytes,
						SpreadsheetFileType.XLSX,
						sheet.getSheetName(),
						headers,
						rows,
						fileWarnings);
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

	private static Sheet findFirstNonEmptySheet(XSSFWorkbook workbook) {
		for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
			Sheet sheet = workbook.getSheetAt(i);
			if (sheet != null && sheet.getPhysicalNumberOfRows() > 0) {
				return sheet;
			}
		}
		return null;
	}

	private static String readCellValue(Cell cell, DataFormatter formatter) {
		if (cell == null) {
			return "";
		}
		if (cell.getCellType() == CellType.FORMULA) {
			return switch (cell.getCachedFormulaResultType()) {
				case STRING -> cell.getStringCellValue().trim();
				case NUMERIC -> formatter.formatRawCellContents(
						cell.getNumericCellValue(),
						cell.getCellStyle() != null ? cell.getCellStyle().getDataFormat() : 0,
						cell.getCellStyle() != null ? cell.getCellStyle().getDataFormatString() : null).trim();
				case BOOLEAN -> Boolean.toString(cell.getBooleanCellValue());
				default -> "";
			};
		}
		return formatter.formatCellValue(cell).trim();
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
