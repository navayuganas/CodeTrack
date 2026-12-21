package com.codetrack.stats;

import com.codetrack.platform.PlatformId;
import com.codetrack.platform.PlatformLookup;

public record UnifiedStudentStats(
		String rollNumber,
		String studentName,
		String email,
		PlatformLookup leetcode,
		PlatformLookup codechef,
		PlatformLookup codeforces) {

	public PlatformLookup lookup(PlatformId platform) {
		return switch (platform) {
			case LEETCODE -> leetcode;
			case CODECHEF -> codechef;
			case CODEFORCES -> codeforces;
		};
	}
}
