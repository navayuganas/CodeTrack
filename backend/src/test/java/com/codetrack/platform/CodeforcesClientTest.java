package com.codetrack.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.codetrack.platform.codechef.CodeChefClient;
import com.codetrack.platform.codeforces.CodeforcesClient;
import com.codetrack.platform.leetcode.LeetCodeClient;
import com.fasterxml.jackson.databind.ObjectMapper;

class CodeforcesClientTest {

	private static final PlatformProperties PROPS = new PlatformProperties(
			Duration.ofMinutes(15),
			new PlatformProperties.Codeforces(
					URI.create("https://codeforces.com/api"),
					Duration.ofSeconds(2),
					Duration.ofSeconds(10),
					Duration.ofSeconds(5),
					2,
					5));

	@Test
	void fetchesProfileRatingHistoryAndDeduplicatedSolvedCount() {
		FakeTransport transport = new FakeTransport(List.of(
				HttpReply.ok("""
						{"status":"OK","result":[{"handle":"Alice","rating":1520,"rank":"specialist","maxRating":1610,"maxRank":"expert"}]}
						"""),
				HttpReply.ok("""
						{"status":"OK","result":[
							{"contestName":"CF Round 900","rank":120,"newRating":1480,"ratingUpdateTimeSeconds":1700000000},
							{"contestName":"CF Round 901","rank":85,"newRating":1520,"ratingUpdateTimeSeconds":1700600000}
						]}
						"""),
				HttpReply.ok("""
						{"status":"OK","result":[
							{"verdict":"OK","problem":{"contestId":1,"index":"A","name":"Theatre Square"}},
							{"verdict":"OK","problem":{"contestId":1,"index":"A","name":"Theatre Square"}}
						]}
						"""),
				HttpReply.ok("""
						{"status":"OK","result":[
							{"verdict":"WRONG_ANSWER","problem":{"contestId":1,"index":"B","name":"Spreadsheets"}}
						]}
						""")));

		CodeforcesClient client = new CodeforcesClient(transport, () -> {}, new ObjectMapper(), PROPS);
		PlatformLookup lookup = client.fetch("alice");

		assertEquals(LookupStatus.SUCCESS, lookup.status());
		assertEquals("Alice", lookup.username());
		assertEquals(1, lookup.stats().totalSolved());
		assertNull(lookup.stats().easySolved());
		assertNull(lookup.stats().mediumSolved());
		assertNull(lookup.stats().hardSolved());
		assertEquals(1520, lookup.stats().currentRating());
		assertNull(lookup.stats().globalRank());
		assertEquals(2, lookup.stats().contestParticipation());
		assertEquals(2, lookup.stats().ratingHistory().size());
		assertEquals("specialist", lookup.codeforces().rankTitle());
		assertEquals(1610, lookup.codeforces().maxRating());
		assertEquals("expert", lookup.codeforces().maxRankTitle());
		assertEquals(4, transport.calls.get());
	}

	@Test
	void handlesUnratedUserWithoutFabricatingRating() {
		FakeTransport transport = new FakeTransport(List.of(
				HttpReply.ok("""
						{"status":"OK","result":[{"handle":"newbie_user"}]}
						"""),
				HttpReply.ok("""
						{"status":"OK","result":[]}
						"""),
				HttpReply.ok("""
						{"status":"OK","result":[]}
						""")));

		CodeforcesClient client = new CodeforcesClient(transport, () -> {}, new ObjectMapper(), PROPS);
		PlatformLookup lookup = client.fetch("newbie_user");

		assertEquals(LookupStatus.SUCCESS, lookup.status());
		assertNull(lookup.stats().currentRating());
		assertEquals(0, lookup.stats().contestParticipation());
		assertEquals(0, lookup.stats().totalSolved());
		assertNull(lookup.codeforces().rankTitle());
		assertNull(lookup.codeforces().maxRating());
	}

	@Test
	void rejectsInvalidUsernameWithoutCallingApi() {
		FakeTransport transport = new FakeTransport(List.of());
		CodeforcesClient client = new CodeforcesClient(transport, () -> {}, new ObjectMapper(), PROPS);

		PlatformLookup lookup = client.fetch("bad handle!");

		assertEquals(LookupStatus.INVALID_USERNAME, lookup.status());
		assertEquals(0, transport.calls.get());
		assertNull(lookup.stats().totalSolved());
	}

	@Test
	void handlesNotFoundRateLimitUnavailableAndTimeout() {
		CodeforcesClient notFound = new CodeforcesClient(
				new FakeTransport(List.of(HttpReply.json(400,
						"""
						{"status":"FAILED","comment":"handles: User with handle ghost999 not found"}
						"""))),
				() -> {}, new ObjectMapper(), PROPS);
		assertEquals(LookupStatus.NOT_FOUND, notFound.fetch("ghost999").status());

		CodeforcesClient rateLimited = new CodeforcesClient(
				new FakeTransport(List.of(HttpReply.json(429, ""))),
				() -> {}, new ObjectMapper(), PROPS);
		assertEquals(LookupStatus.RATE_LIMITED, rateLimited.fetch("alice").status());

		CodeforcesClient serverDown = new CodeforcesClient(
				new FakeTransport(List.of(HttpReply.json(503, ""))),
				() -> {}, new ObjectMapper(), PROPS);
		assertEquals(LookupStatus.UNAVAILABLE, serverDown.fetch("alice").status());

		CodeforcesClient networkError = new CodeforcesClient(
				new FakeTransport(List.of(HttpReply.fail(new IOException("connection reset")))),
				() -> {}, new ObjectMapper(), PROPS);
		assertEquals(LookupStatus.UNAVAILABLE, networkError.fetch("alice").status());

		CodeforcesClient timedOut = new CodeforcesClient(
				new FakeTransport(List.of(HttpReply.fail(new HttpTimeoutException("timed out")))),
				() -> {}, new ObjectMapper(), PROPS);
		PlatformLookup timeoutLookup = timedOut.fetch("alice");
		assertEquals(LookupStatus.FAILED, timeoutLookup.status());
		assertTrue(timeoutLookup.detail().toLowerCase().contains("timed out"));
	}

	@Test
	void returnsPartialDataWhenRatingCallFails() {
		FakeTransport transport = new FakeTransport(List.of(
				HttpReply.ok("""
						{"status":"OK","result":[{"handle":"Alice","rating":1400,"rank":"specialist"}]}
						"""),
				HttpReply.json(503, "")));

		CodeforcesClient client = new CodeforcesClient(transport, () -> {}, new ObjectMapper(), PROPS);
		PlatformLookup lookup = client.fetch("Alice");

		assertEquals(LookupStatus.PARTIAL, lookup.status());
		assertEquals(1400, lookup.stats().currentRating());
		assertNull(lookup.stats().totalSolved());
		assertNull(lookup.stats().contestParticipation());
		assertNull(lookup.stats().ratingHistory());
	}

	@Test
	void leetCodeAndCodeChefReportUnavailableAndNeverFabricateZero() {
		LeetCodeClient leetCode = new LeetCodeClient();
		CodeChefClient codeChef = new CodeChefClient();

		assertFalse(leetCode.info().supported());
		assertFalse(codeChef.info().supported());
		assertEquals(LookupStatus.NOT_PROVIDED, leetCode.fetch("   ").status());
		assertEquals(LookupStatus.NOT_PROVIDED, codeChef.fetch(null).status());

		PlatformLookup lcLookup = leetCode.fetch("alice_lc");
		PlatformLookup ccLookup = codeChef.fetch("alice_cc");
		assertEquals(LookupStatus.UNAVAILABLE, lcLookup.status());
		assertEquals(LookupStatus.UNAVAILABLE, ccLookup.status());
		assertNull(lcLookup.stats().totalSolved());
		assertNull(ccLookup.stats().currentRating());
		assertNotNull(lcLookup.detail());
		assertNotNull(ccLookup.detail());
	}

	private record HttpReply(int statusCode, String body, IOException error) {
		static HttpReply ok(String body) {
			return new HttpReply(200, body, null);
		}

		static HttpReply json(int status, String body) {
			return new HttpReply(status, body, null);
		}

		static HttpReply fail(IOException error) {
			return new HttpReply(0, "", error);
		}
	}

	private static final class FakeTransport implements HttpTransport {

		private final Deque<HttpReply> replies;
		private final AtomicInteger calls = new AtomicInteger();

		private FakeTransport(List<HttpReply> replies) {
			this.replies = new ArrayDeque<>(replies);
		}

		@Override
		public HttpResult get(URI uri, Duration timeout) throws IOException {
			calls.incrementAndGet();
			HttpReply next = replies.removeFirst();
			if (next.error != null) {
				throw next.error;
			}
			return new HttpResult(next.statusCode, next.body);
		}
	}
}
