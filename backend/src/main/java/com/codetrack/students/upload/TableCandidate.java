package com.codetrack.students.upload;

import java.util.List;
import java.util.Map;

import com.codetrack.students.upload.SpreadsheetPreviewResponse.SpreadsheetColumn;

public record TableCandidate(
		String id,
		int sheetIndex,
		String sheetName,
		int headerRowNumber,
		int startColumnIndex,
		int endColumnIndex,
		int dataStartRowNumber,
		int dataEndRowNumber,
		List<SpreadsheetColumn> headers,
		Map<SpreadsheetField, Integer> columnMapping,
		int estimatedStudentRows,
		double confidence,
		boolean recommended,
		String reason,
		List<Map<String, String>> sampleRows) {
}
