package com.codetrack.platform;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;

public interface HttpTransport {

	HttpResult get(URI uri, Duration timeout) throws IOException, InterruptedException;
}
