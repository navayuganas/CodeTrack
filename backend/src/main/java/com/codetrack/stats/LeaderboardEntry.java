package com.codetrack.stats;

import java.util.List;

import com.codetrack.platform.PlatformId;

public record LeaderboardEntry(
		Integer place,
		String rollNumber,
		String studentName,
		Integer bestPlatformRank,
		List<PlatformId> platformsAtBestRank) {
}
