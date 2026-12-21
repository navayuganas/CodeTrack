package com.codetrack.platform;

public interface CodingPlatformClient {

	PlatformId platform();

	PlatformInfo info();

	PlatformLookup fetch(String username);
}
