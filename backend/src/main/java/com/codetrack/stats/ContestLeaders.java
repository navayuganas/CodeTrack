package com.codetrack.stats;

import java.util.List;

import com.codetrack.platform.PlatformId;

public record ContestLeaders(
		PlatformId platform,
		Integer contestParticipation,
		List<String> rollNumbers,
		List<String> studentNames) {
}
