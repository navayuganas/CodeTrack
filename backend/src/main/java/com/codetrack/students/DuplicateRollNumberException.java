package com.codetrack.students;

public class DuplicateRollNumberException extends RuntimeException {

	public DuplicateRollNumberException(String rollNumber) {
		super("Duplicate roll number in the roster: " + rollNumber);
	}
}
