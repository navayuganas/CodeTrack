package com.codetrack.stats;

import com.codetrack.platform.PlatformId;

public record StatisticsQuery(
		String nameContains,
		PlatformId platform,
		SortField sort,
		SortDirection direction) {

	public static StatisticsQuery defaults() {
		return new StatisticsQuery(null, null, SortField.NAME, SortDirection.ASC);
	}
}
