package com.codetrack.stats;

public record RankedStudent(
		int rank,
		String rollNumber,
		String studentName,
		Integer rating,
		Integer problemsSolved,
		Integer contestParticipation) {
}
