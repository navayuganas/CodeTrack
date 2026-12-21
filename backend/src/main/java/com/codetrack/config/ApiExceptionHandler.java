package com.codetrack.config;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import com.codetrack.stats.InvalidAnalyticsQueryException;
import com.codetrack.students.DuplicateRollNumberException;
import com.codetrack.students.EmptyRosterException;
import com.codetrack.students.UnknownStudentException;
import com.codetrack.students.upload.SpreadsheetUploadException;

@RestControllerAdvice
public class ApiExceptionHandler {

	@ExceptionHandler(DuplicateRollNumberException.class)
	public ResponseEntity<Map<String, String>> duplicate(DuplicateRollNumberException exception) {
		return error(HttpStatus.BAD_REQUEST, exception.getMessage());
	}

	@ExceptionHandler(InvalidAnalyticsQueryException.class)
	public ResponseEntity<Map<String, String>> invalidQuery(InvalidAnalyticsQueryException exception) {
		return error(HttpStatus.BAD_REQUEST, exception.getMessage());
	}

	@ExceptionHandler(SpreadsheetUploadException.class)
	public ResponseEntity<Map<String, String>> uploadError(SpreadsheetUploadException exception) {
		return error(exception.getStatus(), exception.getMessage());
	}

	@ExceptionHandler(MaxUploadSizeExceededException.class)
	public ResponseEntity<Map<String, String>> maxUploadSize(MaxUploadSizeExceededException exception) {
		return error(HttpStatus.PAYLOAD_TOO_LARGE, "Uploaded file exceeds the maximum allowed size of 5 MB.");
	}

	@ExceptionHandler(EmptyRosterException.class)
	public ResponseEntity<Map<String, String>> emptyRoster(EmptyRosterException exception) {
		return error(HttpStatus.CONFLICT, exception.getMessage());
	}

	@ExceptionHandler(UnknownStudentException.class)
	public ResponseEntity<Map<String, String>> unknownStudent(UnknownStudentException exception) {
		return error(HttpStatus.NOT_FOUND, exception.getMessage());
	}

	private ResponseEntity<Map<String, String>> error(HttpStatus status, String message) {
		return ResponseEntity.status(status).body(Map.of("message", message));
	}
}
