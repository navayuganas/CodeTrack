package com.codetrack.students.upload;

import java.util.List;
import java.util.Map;

public record SpreadsheetPreviewResponse(
		String fileName,
		long fileSizeBytes,
		SpreadsheetFileType fileType,
		String sheetName,
		List<SpreadsheetColumn> headers,
		Map<SpreadsheetField, Integer> columnMapping,
		Map<SpreadsheetField, Integer> autoDetectedMapping,
		List<SpreadsheetField> missingRequiredColumns,
		List<SpreadsheetField> missingOptionalColumns,
		List<ParsedStudentRow> rows,
		List<String> fileWarnings,
		List<String> fileErrors,
		UploadSummary summary) {

	public record SpreadsheetColumn(int index, String name) {
	}

	public record ParsedStudentRow(
			int rowNumber,
			String rollNumber,
			String studentName,
			String email,
			String leetcodeUsername,
			String codechefUsername,
			String codeforcesUsername,
			RowStatus status,
			List<RowIssue> issues,
			List<String> rawValues) {
	}

	public enum RowStatus {
		VALID,
		WARNING,
		ERROR
	}

	public record RowIssue(
			IssueSeverity severity,
			SpreadsheetField field,
			String code,
			String message) {
	}

	public enum IssueSeverity {
		ERROR,
		WARNING
	}

	public record UploadSummary(
			int totalRows,
			int validRows,
			int warningRows,
			int errorRows,
			int duplicateRollNumbers,
			int missingUsernameRows,
			boolean canConfirm) {
	}
}
