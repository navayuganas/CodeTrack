package com.codetrack.students.upload;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.codetrack.students.upload.SpreadsheetPreviewResponse.SpreadsheetColumn;

@Component
public class ColumnMappingDetector {

	private static final Map<SpreadsheetField, List<String>> EXACT_ALIASES = new EnumMap<>(SpreadsheetField.class);
	private static final Map<SpreadsheetField, List<String>> CONTAINS_ALIASES = new EnumMap<>(SpreadsheetField.class);

	static {
		EXACT_ALIASES.put(SpreadsheetField.ROLL_NUMBER, List.of(
				"roll number", "roll no", "rollno", "roll", "roll num", "roll id",
				"student roll", "student roll number", "student roll no", "student id",
				"reg no", "reg number", "regno", "registration number", "registration no",
				"register number", "register no", "admission number", "admission no",
				"enrollment no", "enrollment number", "enrolment no", "enrolment number",
				"usn", "htno", "hall ticket", "hall ticket no", "id no", "id number"));

		EXACT_ALIASES.put(SpreadsheetField.STUDENT_NAME, List.of(
				"student name", "name", "full name", "fullname", "student full name",
				"candidate name", "learner name", "participant name", "student"));

		EXACT_ALIASES.put(SpreadsheetField.EMAIL, List.of(
				"email", "email address", "email id", "e mail", "e mail address", "e mail id",
				"mail", "mail id", "student email", "student email address", "student email id",
				"college email", "university email", "institutional email", "official email"));

		EXACT_ALIASES.put(SpreadsheetField.LEETCODE_USERNAME, List.of(
				"leetcode username", "leetcode handle", "leetcode id", "leetcode user", "leetcode user name",
				"leetcode profile", "leetcode account", "leetcode", "lc username", "lc handle", "lc id",
				"lc user", "lc profile", "lc account", "lc"));

		EXACT_ALIASES.put(SpreadsheetField.CODECHEF_USERNAME, List.of(
				"codechef username", "codechef handle", "codechef id", "codechef user", "codechef user name",
				"codechef profile", "codechef account", "codechef", "cc username", "cc handle", "cc id",
				"cc user", "cc profile", "cc account", "cc"));

		EXACT_ALIASES.put(SpreadsheetField.CODEFORCES_USERNAME, List.of(
				"codeforces username", "codeforces handle", "codeforces id", "codeforces user",
				"codeforces user name", "codeforces profile", "codeforces account", "codeforces",
				"cf username", "cf handle", "cf id", "cf user", "cf profile", "cf account", "cf"));

		CONTAINS_ALIASES.put(SpreadsheetField.LEETCODE_USERNAME, List.of("leetcode", "leet code"));
		CONTAINS_ALIASES.put(SpreadsheetField.CODECHEF_USERNAME, List.of("codechef", "code chef"));
		CONTAINS_ALIASES.put(SpreadsheetField.CODEFORCES_USERNAME, List.of("codeforces", "code forces"));
		CONTAINS_ALIASES.put(SpreadsheetField.EMAIL, List.of("email", "e mail", "mail id"));
		CONTAINS_ALIASES.put(SpreadsheetField.ROLL_NUMBER,
				List.of("roll no", "roll num", "roll number", "registration", "register no", "reg no", "admission",
						"enrollment", "enrolment", "student id"));
		CONTAINS_ALIASES.put(SpreadsheetField.STUDENT_NAME, List.of("student name", "full name", "candidate name"));
	}

	public DetectionResult detectWithQuality(List<SpreadsheetColumn> headers) {
		Map<SpreadsheetField, Integer> mapping = new EnumMap<>(SpreadsheetField.class);
		Set<SpreadsheetField> exactMatches = new HashSet<>();
		for (SpreadsheetField field : SpreadsheetField.values()) {
			mapping.put(field, null);
		}

		Set<Integer> usedColumns = new HashSet<>();
		List<String> normalizedHeaders = headers.stream()
				.map(column -> normalizeHeader(column.name()))
				.toList();

		// Pass 1: exact alias matches in alias priority order so specific aliases win.
		for (SpreadsheetField field : SpreadsheetField.values()) {
			List<String> aliases = EXACT_ALIASES.getOrDefault(field, List.of());
			Integer matchedIndex = findExactMatch(normalizedHeaders, aliases, usedColumns);
			if (matchedIndex != null) {
				mapping.put(field, matchedIndex);
				exactMatches.add(field);
				usedColumns.add(matchedIndex);
			}
		}

		// Pass 2: fuzzy contains matching for remaining unmapped fields (short headers only).
		for (SpreadsheetField field : SpreadsheetField.values()) {
			if (mapping.get(field) != null) {
				continue;
			}
			List<String> patterns = CONTAINS_ALIASES.getOrDefault(field, List.of());
			Integer matchedIndex = findContainsMatch(normalizedHeaders, patterns, usedColumns);
			if (matchedIndex != null) {
				mapping.put(field, matchedIndex);
				usedColumns.add(matchedIndex);
			}
		}

		return new DetectionResult(mapping, exactMatches);
	}

	public Map<SpreadsheetField, Integer> detect(List<SpreadsheetColumn> headers) {
		return detectWithQuality(headers).mapping();
	}

	public boolean isHeaderAlias(String rawCell) {
		String normalized = normalizeHeader(rawCell);
		if (normalized.isEmpty() || normalized.length() > 45) {
			return false;
		}
		for (SpreadsheetField field : SpreadsheetField.values()) {
			if (EXACT_ALIASES.getOrDefault(field, List.of()).contains(normalized)) {
				return true;
			}
		}
		return false;
	}

	public Map<SpreadsheetField, Integer> resolveMapping(
			List<SpreadsheetColumn> headers,
			Map<SpreadsheetField, Integer> autoDetected,
			Map<SpreadsheetField, Integer> overrides) {

		Map<SpreadsheetField, Integer> resolved = new EnumMap<>(SpreadsheetField.class);
		for (SpreadsheetField field : SpreadsheetField.values()) {
			resolved.put(field, autoDetected.get(field));
		}

		if (overrides == null || overrides.isEmpty()) {
			return resolved;
		}

		Set<Integer> validIndices = new HashSet<>();
		for (SpreadsheetColumn header : headers) {
			validIndices.add(header.index());
		}

		for (Map.Entry<SpreadsheetField, Integer> entry : overrides.entrySet()) {
			SpreadsheetField field = entry.getKey();
			Integer columnIndex = entry.getValue();
			if (columnIndex == null || columnIndex == -1) {
				resolved.put(field, null);
				continue;
			}
			if (columnIndex < -1) {
				throw new SpreadsheetUploadException(
						HttpStatus.BAD_REQUEST,
						"Invalid column index " + columnIndex + " for " + field.displayName() + ".");
			}
			if (!validIndices.contains(columnIndex)) {
				throw new SpreadsheetUploadException(
						HttpStatus.BAD_REQUEST,
						"Column index " + columnIndex + " for " + field.displayName()
								+ " is not present in the selected table.");
			}
			resolved.put(field, columnIndex);
		}

		Map<Integer, SpreadsheetField> used = new java.util.HashMap<>();
		for (SpreadsheetField field : SpreadsheetField.values()) {
			Integer index = resolved.get(field);
			if (index == null) {
				continue;
			}
			SpreadsheetField existing = used.putIfAbsent(index, field);
			if (existing != null) {
				String colName = headers.stream()
						.filter(h -> h.index() == index)
						.map(SpreadsheetColumn::name)
						.findFirst()
						.orElse(String.valueOf(index));
				throw new SpreadsheetUploadException(
						HttpStatus.BAD_REQUEST,
						"Column \"" + colName + "\" is mapped to both "
								+ existing.displayName() + " and " + field.displayName()
								+ ". Each column can only be mapped to one field.");
			}
		}

		return resolved;
	}

	private static Integer findExactMatch(List<String> normalizedHeaders, List<String> aliases, Set<Integer> used) {
		for (String alias : aliases) {
			for (int i = 0; i < normalizedHeaders.size(); i++) {
				if (used.contains(i)) {
					continue;
				}
				if (normalizedHeaders.get(i).equals(alias)) {
					return i;
				}
			}
		}
		return null;
	}

	private static Integer findContainsMatch(List<String> normalizedHeaders, List<String> patterns, Set<Integer> used) {
		for (String pattern : patterns) {
			for (int i = 0; i < normalizedHeaders.size(); i++) {
				if (used.contains(i)) {
					continue;
				}
				String header = normalizedHeaders.get(i);
				// Avoid matching long descriptive sentences/banners as column headings.
				if (header.isEmpty() || header.length() > 45) {
					continue;
				}
				if (header.contains(pattern)) {
					return i;
				}
			}
		}
		return null;
	}

	static String normalizeHeader(String raw) {
		if (raw == null) {
			return "";
		}
		return raw.replace("\uFEFF", "")
				.replaceAll("[\\r\\n\\t]+", " ")
				.toLowerCase(Locale.ROOT)
				.replaceAll("[_\\-/.,:;()\\[\\]{}#*]+", " ")
				.replaceAll("\\s+", " ")
				.trim();
	}

	public record DetectionResult(
			Map<SpreadsheetField, Integer> mapping,
			Set<SpreadsheetField> exactMatches) {
	}
}
