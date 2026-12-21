package com.codetrack.stats;

import java.math.BigDecimal;

import com.codetrack.platform.PlatformId;

public record PlatformProblemSummary(
		PlatformId platform,
		Integer totalSolved,
		Integer studentsWithKnownCount,
		Integer studentsExcluded,
		BigDecimal averageSolved) {
}
