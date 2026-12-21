package com.codetrack.students.upload;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("codetrack.upload")
public record UploadProperties(long maxFileSizeBytes, int maxRows) {

	public UploadProperties {
		if (maxFileSizeBytes <= 0) {
			maxFileSizeBytes = 5L * 1024 * 1024;
		}
		if (maxRows <= 0) {
			maxRows = 5000;
		}
	}
}
