package com.codetrack.stats;

import com.codetrack.platform.LookupStatus;
import com.codetrack.platform.PlatformId;

public record MissingPlatformData(
		String rollNumber,
		String studentName,
		PlatformId platform,
		String username,
		LookupStatus status,
		String reason) {
}
