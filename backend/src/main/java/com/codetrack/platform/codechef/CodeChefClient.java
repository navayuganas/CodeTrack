package com.codetrack.platform.codechef;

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
public class CodeChefClient implements CodingPlatformClient {

	static final String UNAVAILABLE_DETAIL = "CodeChef does not offer an open public API for user statistics. "
			+ "Official API access is restricted, and unofficial stat services are not a permitted source, "
			+ "so CodeTrack does not request CodeChef data.";

	@Override
	public PlatformId platform() {
		return PlatformId.CODECHEF;
	}

	@Override
	public PlatformInfo info() {
		return new PlatformInfo(
				PlatformId.CODECHEF,
				"CodeChef",
				AccessMode.UNAVAILABLE_NO_PUBLIC_API,
				false,
				"No requests made",
				UNAVAILABLE_DETAIL,
				List.of());
	}

	@Override
	public PlatformLookup fetch(String username) {
		if (username == null || username.isBlank()) {
			return PlatformLookup.notProvided(PlatformId.CODECHEF);
		}
		return new PlatformLookup(PlatformId.CODECHEF, username.trim(), LookupStatus.UNAVAILABLE, UNAVAILABLE_DETAIL,
				java.time.Instant.now(), false, SharedStats.unavailable(), null);
	}
}
