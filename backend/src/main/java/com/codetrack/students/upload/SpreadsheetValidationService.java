package com.codetrack.students.upload;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.codetrack.students.upload.SpreadsheetPreviewResponse.DetectionStatus;
import com.codetrack.students.upload.SpreadsheetPreviewResponse.IssueSeverity;
import com.codetrack.students.upload.SpreadsheetPreviewResponse.ParsedStudentRow;
import com.codetrack.students.upload.SpreadsheetPreviewResponse.RawRowPreview;
import com.codetrack.students.upload.SpreadsheetPreviewResponse.RowIssue;
import com.codetrack.students.upload.SpreadsheetPreviewResponse.RowStatus;
import com.codetrack.students.upload.SpreadsheetPreviewResponse.SheetSummary;
import com.codetrack.students.upload.SpreadsheetPreviewResponse.SpreadsheetColumn;
import com.codetrack.students.upload.SpreadsheetPreviewResponse.UploadSummary;
import com.codetrack.students.upload.WorkbookSnapshot.SheetData;
import com.codetrack.students.upload.WorkbookSnapshot.SheetRow;

@Service
public class SpreadsheetValidationService {

	private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
	private static final double CLOSE_SCORE_DELTA = 12.0;
	private static final double MIN_COMPETING_CONFIDENCE = 50.0;
	private static final int MAX_RAW_PREVIEW_ROWS = 20;

	private final ColumnMappingDetector mappingDetector;
	private final StudentTableDetector tableDetector;
	private final UploadProperties properties;

	public SpreadsheetValidationService(
			ColumnMappingDetector mappingDetector,
			StudentTableDetector tableDetector,
			UploadProperties properties) {
		this.mappingDetector = mappingDetector;
		this.tableDetector = tableDetector;
		this.properties = properties;
	}

	public SpreadsheetPreviewResponse analyzeAndValidate(
			WorkbookSnapshot workbook,
			String candidateId,
			Integer requestedSheetIndex,
			Integer requestedHeaderRow,
			Integer requestedStartColumn,
			Integer requestedEndColumn,
			Map<SpreadsheetField, Integer> mappingOverrides) {

		List<SheetSummary> sheetSummaries = workbook.sheets().stream()
				.map(s -> new SheetSummary(s.index(), s.name(), s.totalRows(), s.maxColumns(), s.rows().size()))
				.toList();

		List<TableCandidate> candidates = tableDetector.discover(workbook);
		DetectionStatus detectionStatus = classifyDetection(candidates);
		boolean selectionRequired = detectionStatus != DetectionStatus.RECOMMENDED;

		Selection selection = resolveSelection(
				workbook, candidates, candidateId, requestedSheetIndex, requestedHeaderRow,
				requestedStartColumn, requestedEndColumn);

		SheetData sheet = selection.sheet();
		List<SpreadsheetColumn> headers = selection.headers();
		List<SheetRow> dataRows = selection.dataRows();

		if (dataRows.size() > properties.maxRows()) {
			throw new SpreadsheetUploadException(
					HttpStatus.BAD_REQUEST,
					"Selected table exceeds the maximum allowed row limit of " + properties.maxRows() + " students.");
		}

		Map<SpreadsheetField, Integer> autoDetected = mappingDetector.detect(headers);
		Map<SpreadsheetField, Integer> resolved = mappingDetector.resolveMapping(headers, autoDetected, mappingOverrides);

		List<SpreadsheetField> missingRequired = new ArrayList<>();
		List<SpreadsheetField> missingOptional = new ArrayList<>();
		List<String> fileWarnings = new ArrayList<>(workbook.fileWarnings());
		List<String> fileErrors = new ArrayList<>();

		if (selection.explicitlySelected()) {
			selectionRequired = false;
		}

		if (workbook.sheets().size() > 1 && selection.selectedCandidate() != null) {
			fileWarnings.add("Workbook contains " + workbook.sheets().size()
					+ " worksheets. Selected \"" + sheet.name() + "\" (header row " + selection.headerRowNumber() + ").");
		}

		for (SpreadsheetField field : SpreadsheetField.values()) {
			if (resolved.get(field) == null) {
				if (field.required()) {
					missingRequired.add(field);
				} else {
					missingOptional.add(field);
				}
			}
		}

		if (!missingRequired.isEmpty()) {
			String names = missingRequired.stream().map(SpreadsheetField::displayName).reduce((a, b) -> a + ", " + b)
					.orElse("");
			fileErrors.add("Missing required column mapping: " + names
					+ ". Select a different worksheet/header row or assign them manually below.");
		}

		if (dataRows.isEmpty()) {
			fileErrors.add("No student rows were found below header row " + selection.headerRowNumber()
					+ " in worksheet \"" + sheet.name() + "\".");
		}

		if (!missingOptional.isEmpty()) {
			String names = missingOptional.stream().map(SpreadsheetField::displayName).reduce((a, b) -> a + ", " + b)
					.orElse("");
			fileWarnings.add("Optional columns not mapped: " + names + ".");
		}

		if (detectionStatus == DetectionStatus.MULTIPLE_CANDIDATES && !selection.explicitlySelected()) {
			fileWarnings.add("Multiple plausible student tables were detected. Verify the selected table before confirming.");
		} else if (detectionStatus == DetectionStatus.MANUAL_REQUIRED && !selection.explicitlySelected()) {
			fileWarnings.add("No high-confidence student table was found automatically. Use the manual worksheet, header row, and column mapping controls.");
		}

		// Pre-pass to detect duplicate roll numbers across the selected table (case-insensitive).
		Map<String, List<Integer>> rollOccurrences = new HashMap<>();
		for (SheetRow rawRow : dataRows) {
			String roll = valueAt(rawRow.values(), resolved.get(SpreadsheetField.ROLL_NUMBER));
			if (roll != null) {
				String key = roll.toLowerCase(Locale.ROOT);
				rollOccurrences.computeIfAbsent(key, k -> new ArrayList<>()).add(rawRow.rowNumber());
			}
		}

		List<ParsedStudentRow> parsedRows = new ArrayList<>(dataRows.size());
		int validRows = 0;
		int warningRows = 0;
		int errorRows = 0;
		int missingUsernameRows = 0;
		Set<String> duplicatedKeys = new HashSet<>();

		for (SheetRow rawRow : dataRows) {
			String rollNumber = valueAt(rawRow.values(), resolved.get(SpreadsheetField.ROLL_NUMBER));
			String studentName = valueAt(rawRow.values(), resolved.get(SpreadsheetField.STUDENT_NAME));
			String email = valueAt(rawRow.values(), resolved.get(SpreadsheetField.EMAIL));
			String leetcode = valueAt(rawRow.values(), resolved.get(SpreadsheetField.LEETCODE_USERNAME));
			String codechef = valueAt(rawRow.values(), resolved.get(SpreadsheetField.CODECHEF_USERNAME));
			String codeforces = valueAt(rawRow.values(), resolved.get(SpreadsheetField.CODEFORCES_USERNAME));

			List<RowIssue> issues = new ArrayList<>();

			if (resolved.get(SpreadsheetField.ROLL_NUMBER) != null) {
				if (rollNumber == null) {
					issues.add(new RowIssue(
							IssueSeverity.ERROR,
							SpreadsheetField.ROLL_NUMBER,
							"MISSING_ROLL_NUMBER",
							"Roll number is required."));
				} else {
					String key = rollNumber.toLowerCase(Locale.ROOT);
					List<Integer> occurrences = rollOccurrences.getOrDefault(key, List.of());
					if (occurrences.size() > 1) {
						duplicatedKeys.add(key);
						int firstRow = occurrences.getFirst();
						if (rawRow.rowNumber() == firstRow) {
							String otherRows = occurrences.subList(1, occurrences.size()).stream()
									.map(String::valueOf)
									.reduce((a, b) -> a + ", " + b)
									.orElse("");
							issues.add(new RowIssue(
									IssueSeverity.WARNING,
									SpreadsheetField.ROLL_NUMBER,
									"DUPLICATE_ROLL_NUMBER_ORIGINAL",
									"Roll number '" + rollNumber + "' is duplicated on row " + otherRows + "."));
						} else {
							issues.add(new RowIssue(
									IssueSeverity.ERROR,
									SpreadsheetField.ROLL_NUMBER,
									"DUPLICATE_ROLL_NUMBER",
									"Duplicate roll number '" + rollNumber + "' (first seen on row " + firstRow + ")."));
						}
					}
				}
			}

			if (resolved.get(SpreadsheetField.STUDENT_NAME) != null && studentName == null) {
				issues.add(new RowIssue(
						IssueSeverity.ERROR,
						SpreadsheetField.STUDENT_NAME,
						"MISSING_STUDENT_NAME",
						"Student name is required."));
			}

			if (email != null && !EMAIL_PATTERN.matcher(email).matches()) {
				issues.add(new RowIssue(
						IssueSeverity.WARNING,
						SpreadsheetField.EMAIL,
						"INVALID_EMAIL",
						"Email '" + email + "' does not appear to be valid."));
			}

			boolean hasMissingUsername = false;
			if (leetcode == null) {
				hasMissingUsername = true;
				issues.add(new RowIssue(
						IssueSeverity.WARNING,
						SpreadsheetField.LEETCODE_USERNAME,
						"MISSING_LEETCODE_USERNAME",
						"LeetCode username is missing."));
			} else {
				checkHandleFormat(issues, SpreadsheetField.LEETCODE_USERNAME, leetcode);
			}

			if (codechef == null) {
				hasMissingUsername = true;
				issues.add(new RowIssue(
						IssueSeverity.WARNING,
						SpreadsheetField.CODECHEF_USERNAME,
						"MISSING_CODECHEF_USERNAME",
						"CodeChef username is missing."));
			} else {
				checkHandleFormat(issues, SpreadsheetField.CODECHEF_USERNAME, codechef);
			}

			if (codeforces == null) {
				hasMissingUsername = true;
				issues.add(new RowIssue(
						IssueSeverity.WARNING,
						SpreadsheetField.CODEFORCES_USERNAME,
						"MISSING_CODEFORCES_USERNAME",
						"Codeforces username is missing."));
			} else {
				checkHandleFormat(issues, SpreadsheetField.CODEFORCES_USERNAME, codeforces);
			}

			if (hasMissingUsername) {
				missingUsernameRows++;
			}

			RowStatus status = classify(issues);
			switch (status) {
				case ERROR -> errorRows++;
				case WARNING -> warningRows++;
				case VALID -> validRows++;
			}

			parsedRows.add(new ParsedStudentRow(
					rawRow.rowNumber(),
					rollNumber,
					studentName,
					email,
					leetcode,
					codechef,
					codeforces,
					status,
					issues,
					rawRow.values()));
		}

		boolean canConfirm = missingRequired.isEmpty()
				&& fileErrors.isEmpty()
				&& !parsedRows.isEmpty()
				&& errorRows == 0
				&& !selectionRequired;

		UploadSummary summary = new UploadSummary(
				parsedRows.size(),
				validRows,
				warningRows,
				errorRows,
				duplicatedKeys.size(),
				missingUsernameRows,
				canConfirm);

		List<RawRowPreview> rawPreview = sheet.rows().stream()
				.limit(MAX_RAW_PREVIEW_ROWS)
				.map(r -> new RawRowPreview(r.rowNumber(), r.values()))
				.toList();

		Double confidence = selection.selectedCandidate() != null ? selection.selectedCandidate().confidence() : null;

		return new SpreadsheetPreviewResponse(
				workbook.fileName(),
				workbook.fileSizeBytes(),
				workbook.fileType(),
				sheet.name(),
				headers,
				resolved,
				autoDetected,
				missingRequired,
				missingOptional,
				parsedRows,
				fileWarnings,
				fileErrors,
				summary,
				sheetSummaries,
				candidates,
				selection.selectedCandidate() != null ? selection.selectedCandidate().id() : null,
				sheet.index(),
				selection.headerRowNumber(),
				selectionRequired,
				detectionStatus,
				confidence,
				rawPreview);
	}

	private DetectionStatus classifyDetection(List<TableCandidate> candidates) {
		if (candidates.isEmpty()) {
			return DetectionStatus.MANUAL_REQUIRED;
		}
		TableCandidate top = candidates.getFirst();
		if (!top.recommended()) {
			return DetectionStatus.MANUAL_REQUIRED;
		}
		if (candidates.size() > 1) {
			TableCandidate second = candidates.get(1);
			boolean secondHasRequired = second.columnMapping().get(SpreadsheetField.ROLL_NUMBER) != null
					&& second.columnMapping().get(SpreadsheetField.STUDENT_NAME) != null;
			if (secondHasRequired
					&& second.confidence() >= MIN_COMPETING_CONFIDENCE
					&& (top.confidence() - second.confidence()) <= CLOSE_SCORE_DELTA) {
				return DetectionStatus.MULTIPLE_CANDIDATES;
			}
		}
		return DetectionStatus.RECOMMENDED;
	}

	private Selection resolveSelection(
			WorkbookSnapshot workbook,
			List<TableCandidate> candidates,
			String candidateId,
			Integer requestedSheetIndex,
			Integer requestedHeaderRow,
			Integer requestedStartColumn,
			Integer requestedEndColumn) {

		// 1. Explicit candidate selection
		if (candidateId != null && !candidateId.isBlank()) {
			TableCandidate match = candidates.stream()
					.filter(c -> c.id().equals(candidateId))
					.findFirst()
					.orElseThrow(() -> new SpreadsheetUploadException(
							HttpStatus.BAD_REQUEST,
							"Selected table candidate \"" + candidateId + "\" was not found in the workbook."));
			return fromCandidate(workbook, match, true);
		}

		// 2. Explicit sheet + header row selection
		if (requestedSheetIndex != null || requestedHeaderRow != null) {
			int sheetIndex = requestedSheetIndex != null
					? requestedSheetIndex
					: (!candidates.isEmpty() ? candidates.getFirst().sheetIndex() : firstNonEmptySheetIndex(workbook));
			if (sheetIndex < 0 || sheetIndex >= workbook.sheets().size()) {
				throw new SpreadsheetUploadException(
						HttpStatus.BAD_REQUEST,
						"Selected worksheet index " + sheetIndex + " does not exist.");
			}
			SheetData sheet = workbook.sheets().get(sheetIndex);
			if (sheet.rows().isEmpty()) {
				throw new SpreadsheetUploadException(
						HttpStatus.BAD_REQUEST,
						"Worksheet \"" + sheet.name() + "\" contains no readable rows.");
			}
			int headerRowNum = requestedHeaderRow != null ? requestedHeaderRow : sheet.rows().getFirst().rowNumber();
			int listIndex = -1;
			for (int i = 0; i < sheet.rows().size(); i++) {
				if (sheet.rows().get(i).rowNumber() == headerRowNum) {
					listIndex = i;
					break;
				}
			}
			if (listIndex < 0) {
				throw new SpreadsheetUploadException(
						HttpStatus.BAD_REQUEST,
						"Row " + headerRowNum + " in worksheet \"" + sheet.name() + "\" is empty or out of range.");
			}
			SheetRow headerRow = sheet.rows().get(listIndex);
			int startCol = requestedStartColumn != null ? Math.max(0, requestedStartColumn) : 0;
			int endCol = requestedEndColumn != null
					? Math.min(Math.max(startCol, requestedEndColumn), Math.max(0, headerRow.values().size() - 1))
					: Math.max(startCol, lastNonBlankIndex(headerRow.values()));

			List<SpreadsheetColumn> headers = StudentTableDetector.buildHeaders(headerRow.values(), startCol, endCol);
			List<SheetRow> dataRows = tableDetector.sliceTableRows(
					sheet.rows(), listIndex + 1, startCol, endCol, sheet.bannerRows());

			TableCandidate matchingCandidate = candidates.stream()
					.filter(c -> c.sheetIndex() == sheetIndex && c.headerRowNumber() == headerRowNum && c.startColumnIndex() == startCol)
					.findFirst()
					.orElse(null);

			return new Selection(sheet, matchingCandidate, headerRowNum, headers, dataRows, true);
		}

		// 3. Auto-detected best candidate
		if (!candidates.isEmpty()) {
			return fromCandidate(workbook, candidates.getFirst(), false);
		}

		// 4. Fallback to first non-empty sheet's first row so the mentor can inspect and map manually
		int fallbackSheetIdx = firstNonEmptySheetIndex(workbook);
		SheetData sheet = workbook.sheets().get(fallbackSheetIdx);
		SheetRow firstRow = sheet.rows().getFirst();
		int endCol = Math.max(0, lastNonBlankIndex(firstRow.values()));
		List<SpreadsheetColumn> headers = StudentTableDetector.buildHeaders(firstRow.values(), 0, endCol);
		List<SheetRow> dataRows = tableDetector.sliceTableRows(sheet.rows(), 1, 0, endCol, sheet.bannerRows());
		return new Selection(sheet, null, firstRow.rowNumber(), headers, dataRows, false);
	}

	private Selection fromCandidate(WorkbookSnapshot workbook, TableCandidate candidate, boolean explicit) {
		SheetData sheet = workbook.sheets().get(candidate.sheetIndex());
		int headerListIdx = -1;
		for (int i = 0; i < sheet.rows().size(); i++) {
			if (sheet.rows().get(i).rowNumber() == candidate.headerRowNumber()) {
				headerListIdx = i;
				break;
			}
		}
		List<SheetRow> dataRows = headerListIdx >= 0
				? tableDetector.sliceTableRows(
						sheet.rows(),
						headerListIdx + 1,
						candidate.startColumnIndex(),
						candidate.endColumnIndex(),
						sheet.bannerRows())
				: List.of();
		return new Selection(sheet, candidate, candidate.headerRowNumber(), candidate.headers(), dataRows, explicit);
	}

	private static int firstNonEmptySheetIndex(WorkbookSnapshot workbook) {
		for (SheetData sheet : workbook.sheets()) {
			if (!sheet.rows().isEmpty()) {
				return sheet.index();
			}
		}
		return 0;
	}

	private static int lastNonBlankIndex(List<String> values) {
		for (int i = values.size() - 1; i >= 0; i--) {
			if (!values.get(i).isEmpty()) {
				return i;
			}
		}
		return 0;
	}

	private static void checkHandleFormat(List<RowIssue> issues, SpreadsheetField field, String handle) {
		if (handle.contains("http://") || handle.contains("https://") || handle.contains("/")) {
			issues.add(new RowIssue(
					IssueSeverity.WARNING,
					field,
					"HANDLE_LOOKS_LIKE_URL",
					field.displayName() + " looks like a URL. Enter only the handle."));
		} else if (handle.chars().anyMatch(Character::isWhitespace)) {
			issues.add(new RowIssue(
					IssueSeverity.WARNING,
					field,
					"HANDLE_HAS_WHITESPACE",
					field.displayName() + " contains spaces."));
		}
	}

	private static RowStatus classify(List<RowIssue> issues) {
		boolean hasError = issues.stream().anyMatch(issue -> issue.severity() == IssueSeverity.ERROR);
		if (hasError) {
			return RowStatus.ERROR;
		}
		if (!issues.isEmpty()) {
			return RowStatus.WARNING;
		}
		return RowStatus.VALID;
	}

	private static String valueAt(List<String> values, Integer columnIndex) {
		if (columnIndex == null || columnIndex < 0 || columnIndex >= values.size()) {
			return null;
		}
		String raw = values.get(columnIndex);
		if (raw == null) {
			return null;
		}
		String trimmed = raw.trim();
		return trimmed.isEmpty() ? null : trimmed;
	}

	private record Selection(
			SheetData sheet,
			TableCandidate selectedCandidate,
			int headerRowNumber,
			List<SpreadsheetColumn> headers,
			List<SheetRow> dataRows,
			boolean explicitlySelected) {
	}
}
