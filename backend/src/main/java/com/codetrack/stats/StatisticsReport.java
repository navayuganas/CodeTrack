package com.codetrack.stats;

import java.util.List;

public record StatisticsReport(
		String leaderboardCriterion,
		int totalStudents,
		List<String> duplicateRollNumbersIgnored,
		List<PlatformProblemSummary> problemsByPlatform,
		List<HighestRated> highestRatedByPlatform,
		List<ContestLeaders> mostContestParticipationByPlatform,
		List<MissingPlatformData> missingOrUnavailable,
		List<PlatformRanking> rankings,
		List<LeaderboardEntry> leaderboard,
		List<UnifiedStudentStats> students) {

	public static final String LEADERBOARD_CRITERION = "Each student is placed by their best rank on a single platform. "
			+ "Platform ratings are not added or averaged. "
			+ "Students with no rating on the included platforms are left unranked. "
			+ "Problem counts stay on each platform and are not added into a cross-platform total.";
}
