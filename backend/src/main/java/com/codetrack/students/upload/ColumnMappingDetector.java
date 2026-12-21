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
				"register number", "register no", "enrollment no", "enrollment number",
				"enrolment no", "enrolment number", "usn", "htno", "hall ticket", "hall ticket no", "id"));

		EXACT_ALIASES.put(SpreadsheetField.STUDENT_NAME, List.of(
				"student name", "name", "full name", "fullname", "student full name",
				"student", "candidate name", "learner name", "participant name", "first name"));

		EXACT_ALIASES.put(SpreadsheetField.EMAIL, List.of(
				"email", "email address", "email id", "e mail", "e mail address", "e mail id",
				"mail", "mail id", "student email", "student email address", "student email id",
				"college email", "university email", "institutional email", "official email"));

		EXACT_ALIASES.put(SpreadsheetField.LEETCODE_USERNAME, List.of(
				"leetcode username", "leetcode handle", "leetcode id", "leetcode user", "leetcode user name",
				"leetcode profile", "leetcode account", "leetcode", "lc username", "lc handle", "lc id", "lc user",
				"lc profile", "lc account", "lc"));

		EXACT_ALIASES.put(SpreadsheetField.CODECHEF_USERNAME, List.of(
				"codechef username", "codechef handle", "codechef id", "codechef user", "codechef user name",
				"codechef profile", "codechef account", "codechef", "cc username", "cc handle", "cc id", "cc user",
				"cc profile", "cc account", "cc"));

		EXACT_ALIASES.put(SpreadsheetField.CODEFORCES_USERNAME, List.of(
				"codeforces username", "codeforces handle", "codeforces id", "codeforces user",
				"codeforces user name", "codeforces profile", "codeforces account", "codeforces",
				"cf username", "cf handle", "cf id", "cf user", "cf profile", "cf account", "cf"));

		CONTAINS_ALIASES.put(SpreadsheetField.LEETCODE_USERNAME, List.of("leetcode", "leet code"));
		CONTAINS_ALIASES.put(SpreadsheetField.CODECHEF_USERNAME, List.of("codechef", "code chef"));
		CONTAINS_ALIASES.put(SpreadsheetField.CODEFORCES_USERNAME, List.of("codeforces", "code forces"));
		CONTAINS_ALIASES.put(SpreadsheetField.EMAIL, List.of("email", "e mail", "mail id"));
		CONTAINS_ALIASES.put(SpreadsheetField.ROLL_NUMBER, List.of("roll", "registration", "reg no", "enrollment", "enrolment"));
		CONTAINS_ALIASES.put(SpreadsheetField.STUDENT_NAME, List.of("student name", "full name", "name"));
	}

	public Map<SpreadsheetField, Integer> detect(List<SpreadsheetColumn> headers) {
		Map<SpreadsheetField, Integer> mapping = new EnumMap<>(SpreadsheetField.class);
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
				usedColumns.add(matchedIndex);
			}
		}

		// Pass 2: fuzzy contains matching for remaining unmapped fields.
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

		return mapping;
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

		for (Map.Entry<SpreadsheetField, Integer> entry : overrides.entrySet()) {
			SpreadsheetField field = entry.getKey();
			Integer columnIndex = entry.getValue();
			if (columnIndex == null || columnIndex < 0) {
				if (columnIndex != null && columnIndex < -1) {
					throw new SpreadsheetUploadException(
							HttpStatus.BAD_REQUEST,
							"Invalid column index " + columnIndex + " for " + field.displayName() + ".");
				}
				resolved.put(field, null);
				continue;
			}
			if (columnIndex >= headers.size()) {
				throw new SpreadsheetUploadException(
						HttpStatus.BAD_REQUEST,
						"Column index " + columnIndex + " for " + field.displayName()
								+ " is out of range (file has " + headers.size() + " columns).");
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
				throw new SpreadsheetUploadException(
						HttpStatus.BAD_REQUEST,
						"Column \"" + headers.get(index).name() + "\" is mapped to both "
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
				if (!header.isEmpty() && header.contains(pattern)) {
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
		String cleaned = raw.replace("\uFEFF", "")
				.toLowerCase(Locale.ROOT)
				.replaceAll("[_\\-/.,:;()\\[\\]{}#*]+", " ")
				.replaceAll("\\s+", " ")
				.trim();
		return cleaned;
	}
}
