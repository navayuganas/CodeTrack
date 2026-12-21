package com.codetrack.students;

import jakarta.validation.constraints.NotBlank;

public record StudentInput(
		@NotBlank String rollNumber,
		@NotBlank String studentName,
		String email,
		String leetcodeUsername,
		String codechefUsername,
		String codeforcesUsername) {

	public StudentInput {
		rollNumber = trimToNull(rollNumber);
		studentName = trimToNull(studentName);
		email = trimToNull(email);
		leetcodeUsername = trimToNull(leetcodeUsername);
		codechefUsername = trimToNull(codechefUsername);
		codeforcesUsername = trimToNull(codeforcesUsername);
	}

	public StudentProfile toProfile() {
		return new StudentProfile(rollNumber, studentName, email, leetcodeUsername, codechefUsername, codeforcesUsername);
	}

	private static String trimToNull(String value) {
		if (value == null) {
			return null;
		}
		String trimmed = value.trim();
		return trimmed.isEmpty() ? null : trimmed;
	}
}
