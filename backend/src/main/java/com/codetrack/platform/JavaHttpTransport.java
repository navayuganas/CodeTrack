package com.codetrack.platform;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

public class JavaHttpTransport implements HttpTransport {

	private final HttpClient httpClient;

	public JavaHttpTransport(HttpClient httpClient) {
		this.httpClient = httpClient;
	}

	@Override
	public HttpResult get(URI uri, Duration timeout) throws IOException, InterruptedException {
		HttpRequest request = HttpRequest.newBuilder(uri)
				.timeout(timeout)
				.header("Accept", "application/json")
				.header("User-Agent", "CodeTrack/0.1")
				.GET()
				.build();
		HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		return new HttpResult(response.statusCode(), response.body() == null ? "" : response.body());
	}
}
