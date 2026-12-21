package com.codetrack.platform;

import java.net.URI;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "codetrack.platforms")
public record PlatformProperties(Duration cacheTtl, Codeforces codeforces) {

	public record Codeforces(
			URI baseUrl,
			Duration minInterval,
			Duration requestTimeout,
			Duration connectTimeout,
			int statusPageSize,
			int maxStatusPages) {
	}
}
