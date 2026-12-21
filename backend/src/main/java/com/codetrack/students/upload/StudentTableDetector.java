package com.codetrack.students.upload;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.codetrack.students.upload.ColumnMappingDetector.DetectionResult;
import com.codetrack.students.upload.SpreadsheetPreviewResponse.SpreadsheetColumn;
import com.codetrack.students.upload.WorkbookSnapshot.SheetData;
import com.codetrack.students.upload.WorkbookSnapshot.SheetRow;

@Component
public class StudentTableDetector {

	private static final int MAX_HEADER_SCAN_ROWS = 200;
	private static final int BLANK_ROW_GAP_BREAK = 3;
	private static final double MIN_RECOMMENDED_CONFIDENCE = 55.0;
	private static final Pattern ROLL_PATTERN = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9/_.-]{1,24}$");
	private static final Pattern NAME_PATTERN = Pattern.compile("^[A-Za-z][A-Za-z .'-]{1,60}$");
	private static final Pattern SUMMARY_WORDS = Pattern.compile(
			"^(total|grand total|sub ?total|average|avg|summary|count|note|notes|legend|remarks|signature|prepared by|approved by)\\b.*$",
			Pattern.CASE_INSENSITIVE);

	private final ColumnMappingDetector mappingDetector;

	public StudentTableDetector(ColumnMappingDetector mappingDetector) {
		this.mappingDetector = mappingDetector;
	}

	public List<TableCandidate> discover(WorkbookSnapshot workbook) {
		List<TableCandidate> candidates = new ArrayList<>();

		for (SheetData sheet : workbook.sheets()) {
			if (sheet.rows().isEmpty()) {
				continue;
			}
			List<SheetRow> rows = sheet.rows();
			int scanLimit = Math.min(rows.size(), MAX_HEADER_SCAN_ROWS);

			for (int r = 0; r < scanLimit; r++) {
				SheetRow row = rows.get(r);
				// Horizontal merged banner rows (e.g. "ABC College Student Roster") are titles, not headers.
				if (sheet.bannerRows().contains(row.rowNumber()) && countNonBlank(row.values()) <= 2) {
					continue;
				}
				if (countNonBlank(row.values()) < 2) {
					continue;
				}

				List<ColumnBlock> blocks = splitHorizontalBlocks(row.values());
				for (ColumnBlock block : blocks) {
					if (block.endCol() - block.startCol() < 1) {
						continue;
					}
					List<SpreadsheetColumn> headers = buildHeaders(row.values(), block.startCol(), block.endCol());
					DetectionResult detection = mappingDetector.detectWithQuality(headers);
					Map<SpreadsheetField, Integer> mapping = detection.mapping();

					boolean hasRoll = mapping.get(SpreadsheetField.ROLL_NUMBER) != null;
					boolean hasName = mapping.get(SpreadsheetField.STUDENT_NAME) != null;
					int optionalMapped = countOptionalMapped(mapping);

					// Ignore rows that don't have both required fields, unless strongly header-like with 2+ optional fields.
					if (!(hasRoll && hasName) && !(optionalMapped >= 2 && (hasRoll || hasName))) {
						continue;
					}

					// Require at least 2 actual header-like matches to avoid random data rows.
					int matchedTotal = (hasRoll ? 1 : 0) + (hasName ? 1 : 0) + optionalMapped;
					if (matchedTotal < 2) {
						continue;
					}

					List<SheetRow> dataRows = sliceTableRows(rows, r + 1, block.startCol(), block.endCol(), sheet.bannerRows());
					if (dataRows.isEmpty()) {
						continue;
					}

					Evaluation eval = evaluateDataRows(dataRows, mapping);
					double confidence = computeConfidence(hasRoll, hasName, optionalMapped, detection.exactMatches(), eval);
					if (confidence < 25.0) {
						continue;
					}

					String id = "s" + sheet.index() + "-r" + row.rowNumber() + "-c" + block.startCol();
					String reason = buildReason(hasRoll, hasName, optionalMapped, eval);
					List<Map<String, String>> sampleRows = buildSampleRows(dataRows, mapping);

					candidates.add(new TableCandidate(
							id,
							sheet.index(),
							sheet.name(),
							row.rowNumber(),
							block.startCol(),
							block.endCol(),
							dataRows.getFirst().rowNumber(),
							dataRows.getLast().rowNumber(),
							headers,
							mapping,
							dataRows.size(),
							Math.round(confidence * 10.0) / 10.0,
							false,
							reason,
							sampleRows));
				}
			}
		}

		// Sort by confidence descending, then estimated row count descending.
		candidates.sort(Comparator
				.comparingDouble(TableCandidate::confidence).reversed()
				.thenComparingInt(TableCandidate::estimatedStudentRows).reversed());

		if (!candidates.isEmpty()) {
			TableCandidate top = candidates.getFirst();
			boolean topHasRequired = top.columnMapping().get(SpreadsheetField.ROLL_NUMBER) != null
					&& top.columnMapping().get(SpreadsheetField.STUDENT_NAME) != null;
			if (topHasRequired && top.confidence() >= MIN_RECOMMENDED_CONFIDENCE) {
				candidates.set(0, withRecommended(top, true));
			}
		}

		return candidates;
	}

	public List<SheetRow> sliceTableRows(
			List<SheetRow> allRows,
			int startListIndex,
			int startCol,
			int endCol,
			Set<Integer> bannerRows) {

		List<SheetRow> collected = new ArrayList<>();
		int prevRowNumber = startListIndex > 0 ? allRows.get(startListIndex - 1).rowNumber() : 0;

		for (int i = startListIndex; i < allRows.size(); i++) {
			SheetRow row = allRows.get(i);
			int rowGap = row.rowNumber() - prevRowNumber - 1;
			if (rowGap >= BLANK_ROW_GAP_BREAK && !collected.isEmpty()) {
				break;
			}

			// Stop when encountering another table banner title or another header row after collecting data.
			if (!collected.isEmpty()) {
				if (bannerRows.contains(row.rowNumber()) && countNonBlankInRange(row.values(), startCol, endCol) <= 2) {
					break;
				}
				if (looksLikeNextHeader(row.values(), startCol, endCol)) {
					break;
				}
			}

			int nonBlank = countNonBlankInRange(row.values(), startCol, endCol);
			if (nonBlank == 0) {
				prevRowNumber = row.rowNumber();
				continue;
			}

			if (!collected.isEmpty() && isSummaryRow(row.values(), startCol, endCol)) {
				break;
			}

			collected.add(row);
			prevRowNumber = row.rowNumber();
		}

		return collected;
	}

	private boolean looksLikeNextHeader(List<String> values, int startCol, int endCol) {
		List<SpreadsheetColumn> cols = buildHeaders(values, startCol, endCol);
		DetectionResult detection = mappingDetector.detectWithQuality(cols);
		boolean hasRoll = detection.mapping().get(SpreadsheetField.ROLL_NUMBER) != null;
		boolean hasName = detection.mapping().get(SpreadsheetField.STUDENT_NAME) != null;
		int exactCount = detection.exactMatches().size();
		return hasRoll && hasName && exactCount >= 2;
	}

	static boolean isSummaryRow(List<String> values, int startCol, int endCol) {
		int nonBlank = 0;
		String firstText = "";
		for (int c = startCol; c <= endCol && c < values.size(); c++) {
			String v = values.get(c).trim();
			if (!v.isEmpty()) {
				if (firstText.isEmpty()) {
					firstText = v;
				}
				nonBlank++;
			}
		}
		if (nonBlank <= 2 && SUMMARY_WORDS.matcher(firstText).matches()) {
			return true;
		}
		String lower = firstText.toLowerCase(Locale.ROOT);
		return lower.equals("total") || lower.equals("grand total") || lower.equals("average") || lower.equals("summary");
	}

	private static List<ColumnBlock> splitHorizontalBlocks(List<String> values) {
		int lastNonBlank = -1;
		for (int i = values.size() - 1; i >= 0; i--) {
			if (!values.get(i).isEmpty()) {
				lastNonBlank = i;
				break;
			}
		}
		if (lastNonBlank < 0) {
			return List.of();
		}

		List<ColumnBlock> blocks = new ArrayList<>();
		int start = -1;
		for (int c = 0; c <= lastNonBlank; c++) {
			boolean empty = values.get(c).isEmpty();
			if (!empty && start < 0) {
				start = c;
			} else if (empty && start >= 0) {
				// Treat a single blank column gap as a potential horizontal table separator only when both sides have >= 2 columns.
				int rightNonBlank = countNonBlankInRange(values, c + 1, lastNonBlank);
				if (rightNonBlank >= 2 && (c - start) >= 2) {
					blocks.add(new ColumnBlock(start, c - 1));
					start = -1;
				}
			}
		}
		if (start >= 0) {
			blocks.add(new ColumnBlock(start, lastNonBlank));
		}

		// Also include the full span if multiple blocks were found? No — distinct horizontal tables should stay separate.
		return blocks;
	}

	public static List<SpreadsheetColumn> buildHeaders(List<String> values, int startCol, int endCol) {
		List<SpreadsheetColumn> headers = new ArrayList<>();
		for (int c = startCol; c <= endCol && c < values.size(); c++) {
			String raw = values.get(c).replace("\uFEFF", "").replaceAll("[\\r\\n]+", " ").trim();
			String label = raw.isEmpty() ? "Column " + (c + 1) : raw;
			headers.add(new SpreadsheetColumn(c, label));
		}
		return headers;
	}

	private static Evaluation evaluateDataRows(List<SheetRow> dataRows, Map<SpreadsheetField, Integer> mapping) {
		int sampleSize = Math.min(dataRows.size(), 30);
		int rollTotal = 0;
		int rollPlausible = 0;
		int nameTotal = 0;
		int namePlausible = 0;
		int handleTotal = 0;
		int handlePlausible = 0;
		Set<String> uniqueRolls = new HashSet<>();
		int headerLikeRows = 0;

		Integer rollCol = mapping.get(SpreadsheetField.ROLL_NUMBER);
		Integer nameCol = mapping.get(SpreadsheetField.STUDENT_NAME);
		Integer lcCol = mapping.get(SpreadsheetField.LEETCODE_USERNAME);
		Integer ccCol = mapping.get(SpreadsheetField.CODECHEF_USERNAME);
		Integer cfCol = mapping.get(SpreadsheetField.CODEFORCES_USERNAME);

		for (int i = 0; i < sampleSize; i++) {
			List<String> values = dataRows.get(i).values();
			String roll = get(values, rollCol);
			String name = get(values, nameCol);

			if (!roll.isEmpty()) {
				rollTotal++;
				if (ROLL_PATTERN.matcher(roll).matches() && roll.length() <= 24) {
					rollPlausible++;
					uniqueRolls.add(roll.toLowerCase(Locale.ROOT));
				}
				String lowerRoll = roll.toLowerCase(Locale.ROOT);
				if (lowerRoll.equals("roll no") || lowerRoll.equals("reg no") || lowerRoll.equals("roll number")) {
					headerLikeRows++;
				}
			}

			if (!name.isEmpty()) {
				nameTotal++;
				if (NAME_PATTERN.matcher(name).matches() && !SUMMARY_WORDS.matcher(name).matches()) {
					namePlausible++;
				}
			}

			for (Integer col : List.of(lcCol != null ? lcCol : -1, ccCol != null ? ccCol : -1, cfCol != null ? cfCol : -1)) {
				if (col < 0) {
					continue;
				}
				String h = get(values, col);
				if (!h.isEmpty()) {
					handleTotal++;
					if (!h.contains(" ") && h.length() <= 40) {
						handlePlausible++;
					}
				}
			}
		}

		double rollQuality = rollTotal == 0 ? 0.0 : (double) rollPlausible / rollTotal;
		double nameQuality = nameTotal == 0 ? 0.0 : (double) namePlausible / nameTotal;
		double handleQuality = handleTotal == 0 ? 0.7 : (double) handlePlausible / handleTotal;
		double uniqueness = rollPlausible == 0 ? 0.0 : (double) uniqueRolls.size() / rollPlausible;

		return new Evaluation(dataRows.size(), rollTotal, nameTotal, rollQuality, nameQuality, handleQuality, uniqueness,
				headerLikeRows);
	}

	private static double computeConfidence(
			boolean hasRoll,
			boolean hasName,
			int optionalMapped,
			Set<SpreadsheetField> exactMatches,
			Evaluation eval) {

		double score = 0.0;
		if (hasRoll) {
			score += exactMatches.contains(SpreadsheetField.ROLL_NUMBER) ? 26.0 : 18.0;
		}
		if (hasName) {
			score += exactMatches.contains(SpreadsheetField.STUDENT_NAME) ? 24.0 : 16.0;
		}
		score += Math.min(4, optionalMapped) * 6.0;

		// Penalize if missing either required column so a table with only "Name" is never recommended.
		if (!hasRoll || !hasName) {
			score = Math.min(score, 42.0);
		}

		// Quality of underlying student data.
		score += eval.rollQuality * 10.0;
		score += eval.nameQuality * 10.0;
		score += eval.handleQuality * 4.0;
		score += eval.uniqueness * 4.0;

		// Row count bonus (1 row is tiny; 3+ rows feels like a real roster).
		if (eval.totalRows >= 5) {
			score += 4.0;
		} else if (eval.totalRows >= 2) {
			score += 2.0;
		}

		if (eval.headerLikeRows > 0) {
			score -= 10.0;
		}

		return Math.max(0.0, Math.min(100.0, score));
	}

	private static String buildReason(boolean hasRoll, boolean hasName, int optionalMapped, Evaluation eval) {
		List<String> parts = new ArrayList<>();
		if (hasRoll && hasName) {
			parts.add("Both required columns detected");
		} else if (hasRoll) {
			parts.add("Missing Student Name column");
		} else {
			parts.add("Missing Roll Number column");
		}
		if (optionalMapped > 0) {
			parts.add(optionalMapped + " optional " + (optionalMapped == 1 ? "column" : "columns") + " matched");
		}
		parts.add(eval.totalRows + " plausible " + (eval.totalRows == 1 ? "record" : "records"));
		return String.join(" · ", parts);
	}

	private static List<Map<String, String>> buildSampleRows(List<SheetRow> dataRows, Map<SpreadsheetField, Integer> mapping) {
		List<Map<String, String>> samples = new ArrayList<>();
		int limit = Math.min(3, dataRows.size());
		for (int i = 0; i < limit; i++) {
			List<String> values = dataRows.get(i).values();
			Map<String, String> row = new LinkedHashMap<>();
			for (SpreadsheetField field : SpreadsheetField.values()) {
				Integer col = mapping.get(field);
				row.put(field.name(), get(values, col));
			}
			samples.add(row);
		}
		return samples;
	}

	private static TableCandidate withRecommended(TableCandidate c, boolean recommended) {
		return new TableCandidate(
				c.id(), c.sheetIndex(), c.sheetName(), c.headerRowNumber(),
				c.startColumnIndex(), c.endColumnIndex(), c.dataStartRowNumber(), c.dataEndRowNumber(),
				c.headers(), c.columnMapping(), c.estimatedStudentRows(), c.confidence(),
				recommended, c.reason(), c.sampleRows());
	}

	private static int countOptionalMapped(Map<SpreadsheetField, Integer> mapping) {
		int count = 0;
		for (SpreadsheetField field : SpreadsheetField.values()) {
			if (!field.required() && mapping.get(field) != null) {
				count++;
			}
		}
		return count;
	}

	private static int countNonBlank(List<String> values) {
		int count = 0;
		for (String v : values) {
			if (!v.isEmpty()) {
				count++;
			}
		}
		return count;
	}

	private static int countNonBlankInRange(List<String> values, int startCol, int endCol) {
		int count = 0;
		for (int c = startCol; c <= endCol && c < values.size(); c++) {
			if (!values.get(c).isEmpty()) {
				count++;
			}
		}
		return count;
	}

	private static String get(List<String> values, Integer col) {
		if (col == null || col < 0 || col >= values.size()) {
			return "";
		}
		return values.get(col).trim();
	}

	private record ColumnBlock(int startCol, int endCol) {
	}

	private record Evaluation(
			int totalRows,
			int rollTotal,
			int nameTotal,
			double rollQuality,
			double nameQuality,
			double handleQuality,
			double uniqueness,
			int headerLikeRows) {
	}
}
