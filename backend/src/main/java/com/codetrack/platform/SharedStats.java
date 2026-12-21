package com.codetrack.platform;

import java.util.List;

public record SharedStats(
		Integer totalSolved,
		Integer easySolved,
		Integer mediumSolved,
		Integer hardSolved,
		Integer currentRating,
		Integer globalRank,
		Integer contestParticipation,
		List<ContestRatingPoint> ratingHistory) {

	public static SharedStats unavailable() {
		return new SharedStats(null, null, null, null, null, null, null, null);
	}
}
