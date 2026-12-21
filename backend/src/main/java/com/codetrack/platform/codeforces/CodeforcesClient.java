package com.codetrack.platform.codeforces;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.codetrack.platform.CodeforcesDetails;
import com.codetrack.platform.CodingPlatformClient;
import com.codetrack.platform.ContestRatingPoint;
import com.codetrack.platform.HttpResult;
import com.codetrack.platform.HttpTransport;
import com.codetrack.platform.LookupStatus;
import com.codetrack.platform.PlatformId;
import com.codetrack.platform.PlatformInfo;
import com.codetrack.platform.PlatformInfo.AccessMode;
import com.codetrack.platform.PlatformLookup;
import com.codetrack.platform.PlatformProperties;
import com.codetrack.platform.RequestGate;
import com.codetrack.platform.SharedStats;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@Component
public class CodeforcesClient implements CodingPlatformClient {

	private static final Pattern HANDLE = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._-]{2,23}$");

	private final HttpTransport transport;
	private final RequestGate requestGate;
	private final ObjectMapper objectMapper;
	private final PlatformProperties.Codeforces settings;

	public CodeforcesClient(HttpTransport transport, RequestGate requestGate, ObjectMapper objectMapper,
			PlatformProperties properties) {
		this.transport = transport;
		this.requestGate = requestGate;
		this.objectMapper = objectMapper;
		this.settings = properties.codeforces();
	}

	@Override
	public PlatformId platform() {
		return PlatformId.CODEFORCES;
	}

	@Override
	public PlatformInfo info() {
		return new PlatformInfo(
				PlatformId.CODEFORCES,
				"Codeforces",
				AccessMode.OFFICIAL_PUBLIC_API,
				true,
				"1 request every " + settings.minInterval().toSeconds() + "s (official API limit)",
				"Uses the official Codeforces public REST API (user.info, user.rating, user.status).",
				List.of(
						"Total problems solved (deduplicated OK verdicts)",
						"Current rating & rank title",
						"Max rating & max rank title",
						"Contest participation count",
						"Contest rating history"));
	}

	@Override
	public PlatformLookup fetch(String username) {
		if (username == null || username.isBlank()) {
			return PlatformLookup.notProvided(PlatformId.CODEFORCES);
		}
		String handle = username.trim();
		if (!HANDLE.matcher(handle).matches()) {
			return failed(handle, LookupStatus.INVALID_USERNAME,
					"Codeforces handles are 3 to 24 characters and use letters, digits, dots, underscores, or hyphens");
		}

		JsonNode user;
		try {
			user = readResult(get("user.info?handles=" + encode(handle) + "&checkHistoricHandles=false"));
		}
		catch (CallFailure failure) {
			return failed(handle, failure.status, failure.detail);
		}
		if (user == null || !user.isArray() || user.isEmpty()) {
			return failed(handle, LookupStatus.FAILED, "Codeforces returned no user profile");
		}
		JsonNode profile = user.get(0);

		JsonNode ratingChanges;
		try {
			ratingChanges = readResult(get("user.rating?handle=" + encode(handle)));
		}
		catch (CallFailure failure) {
			return partial(handle, profile, null, null, null, failure);
		}

		SolvedCount solved;
		try {
			solved = countSolved(handle);
		}
		catch (CallFailure failure) {
			return partial(handle, profile, ratingChanges, null, null, failure);
		}

		Integer totalSolved = solved.complete() ? solved.count() : null;
		String detail = solved.complete() ? null
				: "Total solved is unavailable because the Codeforces submission history exceeded the fetch limit";
		return success(handle, profile, ratingChanges, totalSolved, detail);
	}

	private SolvedCount countSolved(String handle) throws CallFailure {
		int pageSize = Math.max(1, settings.statusPageSize());
		int maxPages = Math.max(1, settings.maxStatusPages());
		Set<String> solved = new HashSet<>();
		int from = 1;
		for (int page = 0; page < maxPages; page++) {
			JsonNode submissions = readResult(get("user.status?handle=" + encode(handle) + "&from=" + from + "&count=" + pageSize));
			if (submissions == null || !submissions.isArray()) {
				throw new CallFailure(LookupStatus.FAILED, "Codeforces returned an unreadable submission list");
			}
			for (JsonNode submission : submissions) {
				if (!"OK".equals(text(submission, "verdict"))) {
					continue;
				}
				JsonNode problem = submission.get("problem");
				if (problem == null || problem.get("index") == null || problem.get("index").isNull()) {
					continue;
				}
				String contestKey = problem.hasNonNull("contestId")
						? problem.get("contestId").asText()
						: (problem.hasNonNull("problemsetName") ? problem.get("problemsetName").asText() : "practice");
				String problemKey = problem.get("index").asText();
				if ("practice".equals(contestKey) && problem.hasNonNull("name")) {
					problemKey = problemKey + "/" + problem.get("name").asText();
				}
				solved.add(contestKey + "/" + problemKey);
			}
			if (submissions.size() < pageSize) {
				return new SolvedCount(solved.size(), true);
			}
			from += submissions.size();
		}
		return new SolvedCount(solved.size(), false);
	}

	private PlatformLookup success(String handle, JsonNode profile, JsonNode ratingChanges, Integer totalSolved, String detail) {
		List<ContestRatingPoint> history = ratingHistory(ratingChanges);
		Integer participation = history == null ? null : history.size();
		SharedStats stats = new SharedStats(totalSolved, null, null, null, integer(profile, "rating"), null, participation, history);
		return new PlatformLookup(PlatformId.CODEFORCES, text(profile, "handle") == null ? handle : text(profile, "handle"),
				LookupStatus.SUCCESS, detail, Instant.now(), false, stats, details(profile));
	}

	private PlatformLookup partial(String handle, JsonNode profile, JsonNode ratingChanges, Integer totalSolved,
			String ignored, CallFailure failure) {
		List<ContestRatingPoint> history = ratingChanges == null ? null : ratingHistory(ratingChanges);
		Integer participation = history == null ? null : history.size();
		SharedStats stats = new SharedStats(totalSolved, null, null, null, integer(profile, "rating"), null, participation, history);
		LookupStatus status = failure.status == LookupStatus.RATE_LIMITED ? LookupStatus.RATE_LIMITED : LookupStatus.PARTIAL;
		return new PlatformLookup(PlatformId.CODEFORCES, canonical(profile, handle), status, failure.detail, Instant.now(), false,
				stats, details(profile));
	}

	private List<ContestRatingPoint> ratingHistory(JsonNode ratingChanges) {
		List<ContestRatingPoint> history = new ArrayList<>();
		if (ratingChanges == null || !ratingChanges.isArray()) {
			return history;
		}
		for (JsonNode change : ratingChanges) {
			Long seconds = longValue(change, "ratingUpdateTimeSeconds");
			history.add(new ContestRatingPoint(
					text(change, "contestName"),
					integer(change, "rank"),
					integer(change, "newRating"),
					seconds == null ? null : Instant.ofEpochSecond(seconds)));
		}
		return List.copyOf(history);
	}

	private JsonNode get(String query) throws CallFailure {
		try {
			requestGate.awaitTurn();
			HttpResult result = transport.get(URI.create(settings.baseUrl().toString().replaceAll("/$", "") + "/" + query),
					settings.requestTimeout());
			return interpret(result);
		}
		catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new CallFailure(LookupStatus.FAILED, "Codeforces request was interrupted");
		}
		catch (java.net.http.HttpTimeoutException exception) {
			throw new CallFailure(LookupStatus.FAILED, "Codeforces request timed out");
		}
		catch (IOException exception) {
			throw new CallFailure(LookupStatus.UNAVAILABLE, "Codeforces could not be reached");
		}
	}

	private JsonNode interpret(HttpResult result) throws CallFailure {
		JsonNode root = parse(result.body());
		if (root != null && root.hasNonNull("status")) {
			String status = root.get("status").asText();
			if ("FAILED".equals(status)) {
				throw new CallFailure(failureStatus(result.statusCode(), text(root, "comment")),
						text(root, "comment") == null ? "Codeforces rejected the request" : text(root, "comment"));
			}
			if ("OK".equals(status) && result.statusCode() >= 200 && result.statusCode() < 300) {
				return root;
			}
		}
		if (result.statusCode() == 429) {
			throw new CallFailure(LookupStatus.RATE_LIMITED, "Codeforces rate limit exceeded");
		}
		if (result.statusCode() >= 500) {
			throw new CallFailure(LookupStatus.UNAVAILABLE, "Codeforces returned HTTP " + result.statusCode());
		}
		throw new CallFailure(LookupStatus.FAILED, "Codeforces returned an unexpected response");
	}

	private JsonNode readResult(JsonNode root) throws CallFailure {
		JsonNode result = root.get("result");
		if (result == null || result.isNull()) {
			throw new CallFailure(LookupStatus.FAILED, "Codeforces response did not include a result");
		}
		return result;
	}

	private JsonNode parse(String body) {
		if (body == null || body.isBlank()) {
			return null;
		}
		try {
			return objectMapper.readTree(body);
		}
		catch (IOException exception) {
			return null;
		}
	}

	private LookupStatus failureStatus(int httpStatus, String comment) {
		String normalized = comment == null ? "" : comment.toLowerCase();
		if (httpStatus == 429 || normalized.contains("limit")) {
			return LookupStatus.RATE_LIMITED;
		}
		if (normalized.contains("not found")) {
			return LookupStatus.NOT_FOUND;
		}
		if (httpStatus >= 500) {
			return LookupStatus.UNAVAILABLE;
		}
		return LookupStatus.FAILED;
	}

	private PlatformLookup failed(String handle, LookupStatus status, String detail) {
		return new PlatformLookup(PlatformId.CODEFORCES, handle, status, detail, Instant.now(), false, SharedStats.unavailable(), null);
	}

	private CodeforcesDetails details(JsonNode profile) {
		return new CodeforcesDetails(text(profile, "rank"), integer(profile, "maxRating"), text(profile, "maxRank"));
	}

	private String canonical(JsonNode profile, String fallback) {
		String handle = text(profile, "handle");
		return handle == null ? fallback : handle;
	}

	private static String encode(String handle) {
		return URLEncoder.encode(handle, StandardCharsets.UTF_8);
	}

	private static String text(JsonNode node, String field) {
		if (node == null || !node.hasNonNull(field)) {
			return null;
		}
		String value = node.get(field).asText();
		return value.isBlank() ? null : value;
	}

	private static Integer integer(JsonNode node, String field) {
		if (node == null || !node.hasNonNull(field) || !node.get(field).isNumber()) {
			return null;
		}
		return node.get(field).asInt();
	}

	private static Long longValue(JsonNode node, String field) {
		if (node == null || !node.hasNonNull(field) || !node.get(field).isNumber()) {
			return null;
		}
		return node.get(field).asLong();
	}

	private record SolvedCount(int count, boolean complete) {
	}

	private static final class CallFailure extends Exception {

		private final LookupStatus status;
		private final String detail;

		private CallFailure(LookupStatus status, String detail) {
			this.status = status;
			this.detail = detail;
		}
	}
}
