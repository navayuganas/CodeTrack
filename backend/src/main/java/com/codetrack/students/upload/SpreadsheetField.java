package com.codetrack.students.upload;

public enum SpreadsheetField {
	ROLL_NUMBER("Roll Number", true),
	STUDENT_NAME("Student Name", true),
	EMAIL("Email", false),
	LEETCODE_USERNAME("LeetCode Username", false),
	CODECHEF_USERNAME("CodeChef Username", false),
	CODEFORCES_USERNAME("Codeforces Username", false);

	private final String displayName;
	private final boolean required;

	SpreadsheetField(String displayName, boolean required) {
		this.displayName = displayName;
		this.required = required;
	}

	public String displayName() {
		return displayName;
	}

	public boolean required() {
		return required;
	}
}
