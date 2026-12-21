package com.codetrack.platform;

import java.time.Instant;

public record ContestRatingPoint(
		String contestName,
		Integer contestRank,
		Integer rating,
		Instant ratedAt) {
}
