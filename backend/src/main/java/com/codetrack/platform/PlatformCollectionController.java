package com.codetrack.platform;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.codetrack.stats.UnifiedStudentStats;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api")
public class PlatformCollectionController {

	private final PlatformCollectionService collectionService;

	public PlatformCollectionController(PlatformCollectionService collectionService) {
		this.collectionService = collectionService;
	}

	@GetMapping("/platforms")
	public List<PlatformInfo> platforms() {
		return collectionService.platforms();
	}

	@GetMapping("/stats")
	public List<UnifiedStudentStats> currentStats() {
		return collectionService.snapshot();
	}

	@PostMapping("/stats/fetch")
	public UnifiedStudentStats fetchOne(@Valid @RequestBody PlatformFetchRequest request) {
		return collectionService.fetchOne(request.rollNumber(), request.platform(), request.forceRefresh());
	}

	@PostMapping("/stats/retry-failed")
	public List<UnifiedStudentStats> retryFailed(@RequestParam(required = false) PlatformId platform) {
		return collectionService.retryFailed(platform);
	}
}
