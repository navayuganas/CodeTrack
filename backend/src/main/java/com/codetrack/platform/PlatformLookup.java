package com.codetrack.platform;

import java.time.Instant;

public record PlatformLookup(
		PlatformId platform,
		String username,
		LookupStatus status,
		String detail,
		Instant fetchedAt,
		boolean cached,
		SharedStats stats,
		CodeforcesDetails codeforces) {

	public static PlatformLookup notProvided(PlatformId platform) {
		return new PlatformLookup(platform, null, LookupStatus.NOT_PROVIDED,
				"No username was provided for this platform", null, false, SharedStats.unavailable(), null);
	}

	public static PlatformLookup notFetched(PlatformId platform, String username) {
		return new PlatformLookup(platform, username, LookupStatus.NOT_FETCHED,
				"This platform has not been queried yet", null, false, SharedStats.unavailable(), null);
	}

	public PlatformLookup cachedCopy() {
		return new PlatformLookup(platform, username, status, detail, fetchedAt, true, stats, codeforces);
	}
}
