package com.codetrack.platform.leetcode;

import java.util.List;

import org.springframework.stereotype.Component;

import com.codetrack.platform.CodingPlatformClient;
import com.codetrack.platform.LookupStatus;
import com.codetrack.platform.PlatformId;
import com.codetrack.platform.PlatformInfo;
import com.codetrack.platform.PlatformInfo.AccessMode;
import com.codetrack.platform.PlatformLookup;
import com.codetrack.platform.SharedStats;

@Component
public class LeetCodeClient implements CodingPlatformClient {

	static final String UNAVAILABLE_DETAIL = "LeetCode does not publish a public API for user statistics. "
			+ "Its terms prohibit crawling and scraping, and the website GraphQL endpoint is unofficial, "
			+ "so CodeTrack does not request LeetCode data.";

	@Override
	public PlatformId platform() {
		return PlatformId.LEETCODE;
	}

	@Override
	public PlatformInfo info() {
		return new PlatformInfo(
				PlatformId.LEETCODE,
				"LeetCode",
				AccessMode.UNAVAILABLE_NO_PUBLIC_API,
				false,
				"No requests made",
				UNAVAILABLE_DETAIL,
				List.of());
	}

	@Override
	public PlatformLookup fetch(String username) {
		if (username == null || username.isBlank()) {
			return PlatformLookup.notProvided(PlatformId.LEETCODE);
		}
		return new PlatformLookup(PlatformId.LEETCODE, username.trim(), LookupStatus.UNAVAILABLE, UNAVAILABLE_DETAIL,
				java.time.Instant.now(), false, SharedStats.unavailable(), null);
	}
}
