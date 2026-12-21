package com.codetrack.platform;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.codetrack.stats.UnifiedStudentStats;
import com.codetrack.students.EmptyRosterException;
import com.codetrack.students.StudentProfile;
import com.codetrack.students.StudentRoster;

@Service
public class PlatformCollectionService {

	private final Map<PlatformId, CodingPlatformClient> clients;
	private final StudentRoster roster;
	private final StatsMemory statsMemory;
	private final PlatformProperties properties;
	private final Map<String, CachedLookup> cache = new ConcurrentHashMap<>();
	private final Object memoryLock = new Object();

	public PlatformCollectionService(List<CodingPlatformClient> clients, StudentRoster roster, StatsMemory statsMemory,
			PlatformProperties properties) {
		this.clients = clients.stream().collect(Collectors.toMap(CodingPlatformClient::platform, Function.identity()));
		this.roster = roster;
		this.statsMemory = statsMemory;
		this.properties = properties;
	}

	public List<PlatformInfo> platforms() {
		List<PlatformInfo> infos = new ArrayList<>();
		for (PlatformId id : PlatformId.values()) {
			CodingPlatformClient client = clients.get(id);
			if (client != null) {
				infos.add(client.info());
			}
		}
		return List.copyOf(infos);
	}

	public List<UnifiedStudentStats> snapshot() {
		List<StudentProfile> students = roster.snapshot();
		if (students.isEmpty()) {
			return List.of();
		}
		Map<String, UnifiedStudentStats> existing = indexByRoll(statsMemory.snapshot());
		List<UnifiedStudentStats> merged = new ArrayList<>(students.size());
		for (StudentProfile student : students) {
			UnifiedStudentStats current = existing.get(student.rollNumber());
			if (current != null) {
				merged.add(current);
			} else {
				merged.add(initialStats(student));
			}
		}
		return List.copyOf(merged);
	}

	public List<UnifiedStudentStats> collect() {
		List<StudentProfile> students = roster.snapshot();
		if (students.isEmpty()) {
			throw new EmptyRosterException();
		}
		List<UnifiedStudentStats> collected = new ArrayList<>(students.size());
		for (StudentProfile student : students) {
			collected.add(new UnifiedStudentStats(
					student.rollNumber(),
					student.studentName(),
					student.email(),
					fetch(PlatformId.LEETCODE, student.leetcodeUsername(), false),
					fetch(PlatformId.CODECHEF, student.codechefUsername(), false),
					fetch(PlatformId.CODEFORCES, student.codeforcesUsername(), false)));
		}
		synchronized (memoryLock) {
			statsMemory.replace(collected);
		}
		return List.copyOf(collected);
	}

	public UnifiedStudentStats fetchOne(String rollNumber, PlatformId platform, boolean forceRefresh) {
		List<StudentProfile> students = roster.snapshot();
		if (students.isEmpty()) {
			throw new EmptyRosterException();
		}
		StudentProfile student = roster.find(rollNumber);
		String username = usernameFor(student, platform);
		PlatformLookup updatedLookup = fetch(platform, username, forceRefresh);

		synchronized (memoryLock) {
			Map<String, UnifiedStudentStats> existing = indexByRoll(statsMemory.snapshot());
			List<UnifiedStudentStats> next = new ArrayList<>(students.size());
			UnifiedStudentStats updatedStudent = null;
			for (StudentProfile entry : students) {
				UnifiedStudentStats current = existing.getOrDefault(entry.rollNumber(), initialStats(entry));
				if (entry.rollNumber().equals(student.rollNumber())) {
					current = withLookup(current, platform, updatedLookup);
					updatedStudent = current;
				}
				next.add(current);
			}
			statsMemory.replace(next);
			return updatedStudent;
		}
	}

	public List<UnifiedStudentStats> retryFailed(PlatformId platformFilter) {
		List<StudentProfile> students = roster.snapshot();
		if (students.isEmpty()) {
			throw new EmptyRosterException();
		}
		Map<String, UnifiedStudentStats> currentByRoll = indexByRoll(snapshot());
		Map<PlatformId, Boolean> supportedMap = new EnumMap<>(PlatformId.class);
		for (PlatformId id : PlatformId.values()) {
			CodingPlatformClient client = clients.get(id);
			supportedMap.put(id, client != null && client.info().supported());
		}

		for (StudentProfile student : students) {
			UnifiedStudentStats current = currentByRoll.getOrDefault(student.rollNumber(), initialStats(student));
			for (PlatformId id : PlatformId.values()) {
				if (platformFilter != null && platformFilter != id) {
					continue;
				}
				if (!Boolean.TRUE.equals(supportedMap.get(id))) {
					continue;
				}
				String username = usernameFor(student, id);
				if (username == null || username.isBlank()) {
					continue;
				}
				LookupStatus status = current.lookup(id).status();
				if (isRetryable(status)) {
					fetchOne(student.rollNumber(), id, true);
				}
			}
		}
		return snapshot();
	}

	private PlatformLookup fetch(PlatformId platform, String username, boolean forceRefresh) {
		CodingPlatformClient client = clients.get(platform);
		if (username == null || username.isBlank()) {
			return PlatformLookup.notProvided(platform);
		}
		String trimmed = username.trim();
		String key = platform.name() + "\n" + trimmed.toLowerCase(Locale.ROOT);
		if (!forceRefresh) {
			CachedLookup cached = cache.get(key);
			if (cached != null && cached.expiresAt().isAfter(Instant.now())) {
				return cached.lookup().cachedCopy();
			}
		}
		PlatformLookup lookup = client.fetch(trimmed);
		if (lookup.status() == LookupStatus.SUCCESS) {
			cache.put(key, new CachedLookup(lookup, Instant.now().plus(properties.cacheTtl())));
		} else if (forceRefresh) {
			cache.remove(key);
		}
		return lookup;
	}

	private static boolean isRetryable(LookupStatus status) {
		return status == LookupStatus.FAILED
				|| status == LookupStatus.RATE_LIMITED
				|| status == LookupStatus.UNAVAILABLE
				|| status == LookupStatus.PARTIAL
				|| status == LookupStatus.NOT_FETCHED;
	}

	private static UnifiedStudentStats initialStats(StudentProfile student) {
		return new UnifiedStudentStats(
				student.rollNumber(),
				student.studentName(),
				student.email(),
				placeholder(PlatformId.LEETCODE, student.leetcodeUsername()),
				placeholder(PlatformId.CODECHEF, student.codechefUsername()),
				placeholder(PlatformId.CODEFORCES, student.codeforcesUsername()));
	}

	private static PlatformLookup placeholder(PlatformId platform, String username) {
		if (username == null || username.isBlank()) {
			return PlatformLookup.notProvided(platform);
		}
		return PlatformLookup.notFetched(platform, username.trim());
	}

	private static String usernameFor(StudentProfile student, PlatformId platform) {
		return switch (platform) {
			case LEETCODE -> student.leetcodeUsername();
			case CODECHEF -> student.codechefUsername();
			case CODEFORCES -> student.codeforcesUsername();
		};
	}

	private static UnifiedStudentStats withLookup(UnifiedStudentStats current, PlatformId platform,
			PlatformLookup lookup) {
		return new UnifiedStudentStats(
				current.rollNumber(),
				current.studentName(),
				current.email(),
				platform == PlatformId.LEETCODE ? lookup : current.leetcode(),
				platform == PlatformId.CODECHEF ? lookup : current.codechef(),
				platform == PlatformId.CODEFORCES ? lookup : current.codeforces());
	}

	private static Map<String, UnifiedStudentStats> indexByRoll(List<UnifiedStudentStats> list) {
		Map<String, UnifiedStudentStats> map = new HashMap<>();
		for (UnifiedStudentStats item : list) {
			map.put(item.rollNumber(), item);
		}
		return map;
	}

	private record CachedLookup(PlatformLookup lookup, Instant expiresAt) {
	}
}
