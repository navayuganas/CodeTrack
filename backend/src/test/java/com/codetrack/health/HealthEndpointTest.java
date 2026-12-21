package com.codetrack.health;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class HealthEndpointTest {

	@Autowired
	private TestRestTemplate restTemplate;

	@Test
	void healthEndpointReportsUp() {
		ResponseEntity<HealthResponse> response = restTemplate.getForEntity("/api/health", HealthResponse.class);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).isNotNull();
		assertThat(response.getBody().status()).isEqualTo("UP");
		assertThat(response.getBody().service()).isEqualTo("codetrack");
		assertThat(response.getBody().timestamp()).isNotNull();
	}
}
