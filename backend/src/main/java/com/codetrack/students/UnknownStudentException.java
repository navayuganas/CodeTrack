package com.codetrack.students;

public class UnknownStudentException extends RuntimeException {

	public UnknownStudentException(String rollNumber) {
		super("No student with roll number " + rollNumber + " is stored in memory");
	}
}
