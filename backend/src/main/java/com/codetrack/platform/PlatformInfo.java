package com.codetrack.platform;

import java.util.List;

public record PlatformInfo(
		PlatformId platform,
		String name,
		AccessMode accessMode,
		boolean supported,
		String rateLimitPolicy,
		String note,
		List<String> providedFields) {

	public enum AccessMode {
		OFFICIAL_PUBLIC_API,
		UNAVAILABLE_NO_PUBLIC_API
	}
}
