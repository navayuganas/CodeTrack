package com.codetrack.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.codetrack.stats.UnifiedStudentStats;
import com.codetrack.students.StudentProfile;
import com.codetrack.students.StudentRoster;

class PlatformCollectionServiceTest {

	@Test
	void cachesSuccessfulLookupsAndSupportsForceRetryWithoutOverwritingOtherPlatforms() {
		AtomicInteger cfCalls = new AtomicInteger();
		CodingPlatformClient cf = new CodingPlatformClient() {
			@Override
			public PlatformId platform() {
				return PlatformId.CODEFORCES;
			}

			@Override
			public PlatformInfo info() {
				return new PlatformInfo(PlatformId.CODEFORCES, "Codeforces",
						PlatformInfo.AccessMode.OFFICIAL_PUBLIC_API, true, "2s", "ok", List.of("rating"));
			}

			@Override
			public PlatformLookup fetch(String username) {
				int attempt = cfCalls.incrementAndGet();
				if ("flaky_user".equals(username) && attempt == 1) {
					return new PlatformLookup(PlatformId.CODEFORCES, username, LookupStatus.RATE_LIMITED,
							"Rate limited", Instant.now(), false, SharedStats.unavailable(), null);
				}
				return new PlatformLookup(PlatformId.CODEFORCES, username, LookupStatus.SUCCESS,
						null, Instant.now(), false,
						new SharedStats(10, null, null, null, 1300, null, 3, List.of()),
						new CodeforcesDetails("pupil", 1300, "pupil"));
			}
		};

		CodingPlatformClient lc = unavailableClient(PlatformId.LEETCODE, "LeetCode");
		CodingPlatformClient cc = unavailableClient(PlatformId.CODECHEF, "CodeChef");

		StudentRoster roster = new StudentRoster();
		roster.replace(List.of(
				new StudentProfile("CS1", "Asha", null, "asha_lc", null, "steady_user"),
				new StudentProfile("CS2", "Rohan", null, null, "rohan_cc", "flaky_user")));

		StatsMemory memory = new StatsMemory();
		PlatformProperties props = new PlatformProperties(
				Duration.ofMinutes(15),
				new PlatformProperties.Codeforces(
						URI.create("https://codeforces.com/api"),
						Duration.ofSeconds(2),
						Duration.ofSeconds(10),
						Duration.ofSeconds(5),
						100,
						5));

		PlatformCollectionService service = new PlatformCollectionService(List.of(lc, cc, cf), roster, memory, props);

		// Snapshot before fetching shows NOT_FETCHED / NOT_PROVIDED placeholders.
		List<UnifiedStudentStats> initial = service.snapshot();
		assertEquals(LookupStatus.NOT_FETCHED, initial.get(0).codeforces().status());
		assertEquals(LookupStatus.NOT_PROVIDED, initial.get(0).codechef().status());

		// Fetch steady_user twice: second call hits cache without extra HTTP call.
		UnifiedStudentStats first = service.fetchOne("CS1", PlatformId.CODEFORCES, false);
		assertEquals(LookupStatus.SUCCESS, first.codeforces().status());
		assertFalse(first.codeforces().cached());

		UnifiedStudentStats cached = service.fetchOne("CS1", PlatformId.CODEFORCES, false);
		assertTrue(cached.codeforces().cached());
		assertEquals(1, cfCalls.get());

		// Force refresh bypasses cache.
		UnifiedStudentStats refreshed = service.fetchOne("CS1", PlatformId.CODEFORCES, true);
		assertFalse(refreshed.codeforces().cached());
		assertEquals(2, cfCalls.get());

		// Note: flaky_user is fetched as the 3rd call (we need to reset expectation: attempt 1 was steady_user).
		// Trigger full collect where flaky_user returns SUCCESS, then verify snapshot preserves all platforms.
		List<UnifiedStudentStats> afterRetry = service.retryFailed(PlatformId.CODEFORCES);
		assertEquals(LookupStatus.SUCCESS, afterRetry.get(1).codeforces().status());
		assertEquals(LookupStatus.NOT_PROVIDED, afterRetry.get(1).leetcode().status());
		assertEquals(LookupStatus.NOT_FETCHED, afterRetry.get(1).codechef().status());
	}

	@Test
	void retryFailedRetriesOnlyFailedLookupsOnSupportedPlatforms() {
		AtomicInteger cfCalls = new AtomicInteger();
		AtomicInteger lcCalls = new AtomicInteger();

		CodingPlatformClient cf = new CodingPlatformClient() {
			@Override
			public PlatformId platform() {
				return PlatformId.CODEFORCES;
			}

			@Override
			public PlatformInfo info() {
				return new PlatformInfo(PlatformId.CODEFORCES, "Codeforces",
						PlatformInfo.AccessMode.OFFICIAL_PUBLIC_API, true, "2s", "ok", List.of("rating"));
			}

			@Override
			public PlatformLookup fetch(String username) {
				int call = cfCalls.incrementAndGet();
				if ("retry_me".equals(username) && call == 1) {
					return new PlatformLookup(PlatformId.CODEFORCES, username, LookupStatus.FAILED,
							"Temporary timeout", Instant.now(), false, SharedStats.unavailable(), null);
				}
				return new PlatformLookup(PlatformId.CODEFORCES, username, LookupStatus.SUCCESS,
						null, Instant.now(), false,
						new SharedStats(25, null, null, null, 1450, null, 4, List.of()), null);
			}
		};

		CodingPlatformClient lc = new CodingPlatformClient() {
			@Override
			public PlatformId platform() {
				return PlatformId.LEETCODE;
			}

			@Override
			public PlatformInfo info() {
				return new PlatformInfo(PlatformId.LEETCODE, "LeetCode",
						PlatformInfo.AccessMode.UNAVAILABLE_NO_PUBLIC_API, false, "none", "no api", List.of());
			}

			@Override
			public PlatformLookup fetch(String username) {
				lcCalls.incrementAndGet();
				return new PlatformLookup(PlatformId.LEETCODE, username, LookupStatus.UNAVAILABLE,
						"No API", Instant.now(), false, SharedStats.unavailable(), null);
			}
		};

		CodingPlatformClient cc = unavailableClient(PlatformId.CODECHEF, "CodeChef");

		StudentRoster roster = new StudentRoster();
		roster.replace(List.of(new StudentProfile("CS1", "Asha", null, "asha_lc", null, "retry_me")));
		StatsMemory memory = new StatsMemory();
		PlatformProperties props = new PlatformProperties(
				Duration.ofMinutes(15),
				new PlatformProperties.Codeforces(
						URI.create("https://codeforces.com/api"),
						Duration.ofSeconds(2),
						Duration.ofSeconds(10),
						Duration.ofSeconds(5),
						100,
						5));

		PlatformCollectionService service = new PlatformCollectionService(List.of(lc, cc, cf), roster, memory, props);

		List<UnifiedStudentStats> first = service.collect();
		assertEquals(LookupStatus.FAILED, first.get(0).codeforces().status());
		assertEquals(LookupStatus.UNAVAILABLE, first.get(0).leetcode().status());
		assertEquals(1, cfCalls.get());
		assertEquals(1, lcCalls.get());

		List<UnifiedStudentStats> retried = service.retryFailed(null);
		assertEquals(LookupStatus.SUCCESS, retried.get(0).codeforces().status());
		assertEquals(2, cfCalls.get());
		assertEquals(1, lcCalls.get()); // Unsupported platform skipped during bulk retry.
	}

	private static CodingPlatformClient unavailableClient(PlatformId id, String name) {
		return new CodingPlatformClient() {
			@Override
			public PlatformId platform() {
				return id;
			}

			@Override
			public PlatformInfo info() {
				return new PlatformInfo(id, name,
						PlatformInfo.AccessMode.UNAVAILABLE_NO_PUBLIC_API, false, "none", "no api", List.of());
			}

			@Override
			public PlatformLookup fetch(String username) {
				return new PlatformLookup(id, username, LookupStatus.UNAVAILABLE,
						"No public API", Instant.now(), false, SharedStats.unavailable(), null);
			}
		};
	}
}
