package com.codetrack.students;

import java.util.List;

import org.springframework.stereotype.Component;

@Component
public class StudentRoster {

	private List<StudentProfile> students = List.of();

	public synchronized List<StudentProfile> snapshot() {
		return students;
	}

	public synchronized StudentProfile find(String rollNumber) {
		return students.stream()
				.filter(student -> student.rollNumber().equals(rollNumber))
				.findFirst()
				.orElseThrow(() -> new UnknownStudentException(rollNumber));
	}

	public synchronized void replace(List<StudentProfile> incoming) {
		java.util.Set<String> seen = new java.util.HashSet<>();
		for (StudentProfile student : incoming) {
			if (!seen.add(student.rollNumber())) {
				throw new DuplicateRollNumberException(student.rollNumber());
			}
		}
		students = List.copyOf(incoming);
	}
}
