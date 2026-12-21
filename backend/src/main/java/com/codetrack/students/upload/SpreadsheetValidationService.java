package com.codetrack.students.upload;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import com.codetrack.students.upload.ParsedSpreadsheet.RawRow;
import com.codetrack.students.upload.SpreadsheetPreviewResponse.IssueSeverity;
import com.codetrack.students.upload.SpreadsheetPreviewResponse.ParsedStudentRow;
import com.codetrack.students.upload.SpreadsheetPreviewResponse.RowIssue;
import com.codetrack.students.upload.SpreadsheetPreviewResponse.RowStatus;
import com.codetrack.students.upload.SpreadsheetPreviewResponse.UploadSummary;

@Service
public class SpreadsheetValidationService {

	private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

	private final ColumnMappingDetector mappingDetector;

	public SpreadsheetValidationService(ColumnMappingDetector mappingDetector) {
		this.mappingDetector = mappingDetector;
	}

	public SpreadsheetPreviewResponse validate(
			ParsedSpreadsheet spreadsheet,
			Map<SpreadsheetField, Integer> mappingOverrides) {

		Map<SpreadsheetField, Integer> autoDetected = mappingDetector.detect(spreadsheet.headers());
		Map<SpreadsheetField, Integer> resolved = mappingDetector.resolveMapping(
				spreadsheet.headers(),
				autoDetected,
				mappingOverrides);

		List<SpreadsheetField> missingRequired = new ArrayList<>();
		List<SpreadsheetField> missingOptional = new ArrayList<>();
		List<String> fileWarnings = new ArrayList<>(spreadsheet.fileWarnings());
		List<String> fileErrors = new ArrayList<>();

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
					+ ". Use the column mapping controls below to assign them.");
		}

		if (spreadsheet.rows().isEmpty()) {
			fileErrors.add("No student rows were found below the header row.");
		}

		if (!missingOptional.isEmpty()) {
			String names = missingOptional.stream().map(SpreadsheetField::displayName).reduce((a, b) -> a + ", " + b)
					.orElse("");
			fileWarnings.add("Optional columns not mapped: " + names + ".");
		}

		// Pre-pass to locate duplicate roll numbers across the spreadsheet (case-insensitive).
		Map<String, List<Integer>> rollOccurrences = new HashMap<>();
		for (RawRow rawRow : spreadsheet.rows()) {
			String roll = valueAt(rawRow.values(), resolved.get(SpreadsheetField.ROLL_NUMBER));
			if (roll != null) {
				String key = roll.toLowerCase(Locale.ROOT);
				rollOccurrences.computeIfAbsent(key, k -> new ArrayList<>()).add(rawRow.rowNumber());
			}
		}

		List<ParsedStudentRow> parsedRows = new ArrayList<>(spreadsheet.rows().size());
		int validRows = 0;
		int warningRows = 0;
		int errorRows = 0;
		int missingUsernameRows = 0;
		Set<String> duplicatedKeys = new HashSet<>();

		for (RawRow rawRow : spreadsheet.rows()) {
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
						int firstRow = occurrences.get(0);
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
				&& errorRows == 0;

		UploadSummary summary = new UploadSummary(
				parsedRows.size(),
				validRows,
				warningRows,
				errorRows,
				duplicatedKeys.size(),
				missingUsernameRows,
				canConfirm);

		return new SpreadsheetPreviewResponse(
				spreadsheet.fileName(),
				spreadsheet.fileSizeBytes(),
				spreadsheet.fileType(),
				spreadsheet.sheetName(),
				spreadsheet.headers(),
				resolved,
				autoDetected,
				missingRequired,
				missingOptional,
				parsedRows,
				fileWarnings,
				fileErrors,
				summary);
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
}
