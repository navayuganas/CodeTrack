package com.codetrack.platform;

import java.net.http.HttpClient;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(PlatformProperties.class)
public class PlatformConfig {

	@Bean
	HttpClient platformHttpClient(PlatformProperties properties) {
		return HttpClient.newBuilder()
				.connectTimeout(properties.codeforces().connectTimeout())
				.followRedirects(HttpClient.Redirect.NORMAL)
				.build();
	}

	@Bean
	HttpTransport httpTransport(HttpClient platformHttpClient) {
		return new JavaHttpTransport(platformHttpClient);
	}

	@Bean
	RequestGate codeforcesRequestGate(PlatformProperties properties) {
		return new SleepingRequestGate(properties.codeforces().minInterval());
	}
}
