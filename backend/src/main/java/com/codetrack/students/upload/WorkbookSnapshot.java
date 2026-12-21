package com.codetrack.students.upload;

import java.util.List;
import java.util.Set;

record WorkbookSnapshot(
		String fileName,
		long fileSizeBytes,
		SpreadsheetFileType fileType,
		List<SheetData> sheets,
		List<String> fileWarnings) {

	record SheetData(
			int index,
			String name,
			int totalRows,
			int maxColumns,
			List<SheetRow> rows,
			Set<Integer> bannerRows) {
	}

	record SheetRow(int rowNumber, List<String> values) {
	}
}
