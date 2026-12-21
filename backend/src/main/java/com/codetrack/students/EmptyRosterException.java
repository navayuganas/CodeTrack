package com.codetrack.students;

public class EmptyRosterException extends RuntimeException {

	public EmptyRosterException() {
		super("No student records are stored. Upload or submit a roster before collecting statistics.");
	}
}
