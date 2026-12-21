package com.codetrack.students.upload;

import java.util.List;

import com.codetrack.students.upload.SpreadsheetPreviewResponse.SpreadsheetColumn;

record ParsedSpreadsheet(
		String fileName,
		long fileSizeBytes,
		SpreadsheetFileType fileType,
		String sheetName,
		List<SpreadsheetColumn> headers,
		List<RawRow> rows,
		List<String> fileWarnings) {

	record RawRow(int rowNumber, List<String> values) {
	}
}
