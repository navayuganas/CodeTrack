package com.codetrack.platform;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record PlatformFetchRequest(
		@NotBlank String rollNumber,
		@NotNull PlatformId platform,
		boolean forceRefresh) {
}
