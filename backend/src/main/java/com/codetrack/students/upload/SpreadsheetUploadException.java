package com.codetrack.students.upload;

import org.springframework.http.HttpStatus;

public class SpreadsheetUploadException extends RuntimeException {

	private final HttpStatus status;

	public SpreadsheetUploadException(HttpStatus status, String message) {
		super(message);
		this.status = status;
	}

	public SpreadsheetUploadException(HttpStatus status, String message, Throwable cause) {
		super(message, cause);
		this.status = status;
	}

	public HttpStatus getStatus() {
		return status;
	}
}
