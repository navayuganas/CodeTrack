package com.codetrack.stats;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.codetrack.platform.PlatformCollectionService;
import com.codetrack.platform.PlatformId;
import com.codetrack.platform.StatsMemory;

@RestController
@RequestMapping("/api")
public class AnalyticsController {

	private final PlatformCollectionService collectionService;
	private final StatsMemory statsMemory;
	private final StatisticsCalculator calculator;

	public AnalyticsController(PlatformCollectionService collectionService, StatsMemory statsMemory,
			StatisticsCalculator calculator) {
		this.collectionService = collectionService;
		this.statsMemory = statsMemory;
		this.calculator = calculator;
	}

	@PostMapping("/stats/collect")
	public List<UnifiedStudentStats> collect() {
		return collectionService.collect();
	}

	@GetMapping("/analytics")
	public StatisticsReport analytics(
			@RequestParam(required = false) String name,
			@RequestParam(required = false) PlatformId platform,
			@RequestParam(required = false, defaultValue = "NAME") SortField sort,
			@RequestParam(required = false, defaultValue = "ASC") SortDirection direction) {
		return calculator.calculate(statsMemory.snapshot(), new StatisticsQuery(name, platform, sort, direction));
	}
}
