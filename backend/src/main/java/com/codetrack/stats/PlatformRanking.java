package com.codetrack.stats;

import java.util.List;

import com.codetrack.platform.PlatformId;

public record PlatformRanking(
		PlatformId platform,
		String criterion,
		List<RankedStudent> students) {

	public static final String CRITERION = "Ordered by current rating on this platform. Missing ratings are left unranked and are not treated as zero.";
}
