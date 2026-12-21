package com.codetrack.stats;

import java.util.List;

import com.codetrack.platform.PlatformId;

public record HighestRated(
		PlatformId platform,
		Integer rating,
		List<String> rollNumbers,
		List<String> studentNames) {
}
