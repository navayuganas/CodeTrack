package com.codetrack.stats;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.codetrack.platform.LookupStatus;
import com.codetrack.platform.PlatformId;
import com.codetrack.platform.PlatformLookup;
import com.codetrack.platform.SharedStats;

@Component
public class StatisticsCalculator {

	public StatisticsReport calculate(List<UnifiedStudentStats> records, StatisticsQuery query) {
		StatisticsQuery safeQuery = query == null ? StatisticsQuery.defaults() : query;
		validate(safeQuery);

		LinkedHashMap<String, UnifiedStudentStats> unique = new LinkedHashMap<>();
		List<String> duplicates = new ArrayList<>();
		for (UnifiedStudentStats record : records) {
			if (record.rollNumber() == null || record.rollNumber().isBlank()) {
				throw new IllegalArgumentException("Student roll number is required");
			}
			if (unique.containsKey(record.rollNumber())) {
				duplicates.add(record.rollNumber());
				continue;
			}
			unique.put(record.rollNumber(), record);
		}

		List<UnifiedStudentStats> cohort = unique.values().stream()
				.filter(student -> matchesName(student, safeQuery.nameContains()))
				.toList();

		List<PlatformId> platforms = safeQuery.platform() == null
				? List.of(PlatformId.values())
				: List.of(safeQuery.platform());

		List<PlatformRanking> rankings = platforms.stream().map(platform -> ranking(platform, cohort)).toList();
		Map<String, BestRank> bestRanks = bestRanks(rankings);
		Map<String, Integer> rankedPlatforms = rankedPlatformCounts(rankings);

		return new StatisticsReport(
				StatisticsReport.LEADERBOARD_CRITERION,
				cohort.size(),
				List.copyOf(duplicates),
				platforms.stream().map(platform -> problems(platform, cohort)).toList(),
				platforms.stream().map(platform -> highestRated(platform, cohort)).toList(),
				platforms.stream().map(platform -> contestLeaders(platform, cohort)).toList(),
				missing(platforms, cohort),
				rankings,
				leaderboard(cohort, bestRanks, rankedPlatforms),
				sortStudents(cohort, safeQuery));
	}

	private void validate(StatisticsQuery query) {
		SortField sort = query.sort() == null ? SortField.NAME : query.sort();
		if ((sort == SortField.RATING || sort == SortField.SOLVED) && query.platform() == null) {
			throw new InvalidAnalyticsQueryException(
					"Sorting by rating or problems solved requires a platform, so ratings from different platforms are not combined");
		}
	}

	private PlatformProblemSummary problems(PlatformId platform, List<UnifiedStudentStats> cohort) {
		int known = 0;
		int excluded = 0;
		int sum = 0;
		for (UnifiedStudentStats student : cohort) {
			Integer solved = solved(student, platform);
			if (solved == null) {
				excluded++;
			}
			else {
				known++;
				sum += solved;
			}
		}
		BigDecimal average = known == 0
				? null
				: BigDecimal.valueOf(sum).divide(BigDecimal.valueOf(known), 2, RoundingMode.HALF_UP);
		return new PlatformProblemSummary(platform, known == 0 ? null : sum, known, excluded, average);
	}

	private HighestRated highestRated(PlatformId platform, List<UnifiedStudentStats> cohort) {
		Integer best = null;
		List<UnifiedStudentStats> leaders = new ArrayList<>();
		for (UnifiedStudentStats student : cohort) {
			Integer rating = rating(student, platform);
			if (rating == null) {
				continue;
			}
			if (best == null || rating > best) {
				best = rating;
				leaders.clear();
				leaders.add(student);
			}
			else if (rating.equals(best)) {
				leaders.add(student);
			}
		}
		leaders.sort(Comparator.comparing(UnifiedStudentStats::studentName, String.CASE_INSENSITIVE_ORDER));
		return new HighestRated(platform, best, rolls(leaders), names(leaders));
	}

	private ContestLeaders contestLeaders(PlatformId platform, List<UnifiedStudentStats> cohort) {
		Integer best = null;
		List<UnifiedStudentStats> leaders = new ArrayList<>();
		for (UnifiedStudentStats student : cohort) {
			Integer contests = contests(student, platform);
			if (contests == null) {
				continue;
			}
			if (best == null || contests > best) {
				best = contests;
				leaders.clear();
				leaders.add(student);
			}
			else if (contests.equals(best)) {
				leaders.add(student);
			}
		}
		leaders.sort(Comparator.comparing(UnifiedStudentStats::studentName, String.CASE_INSENSITIVE_ORDER));
		return new ContestLeaders(platform, best, rolls(leaders), names(leaders));
	}

	private List<MissingPlatformData> missing(List<PlatformId> platforms, List<UnifiedStudentStats> cohort) {
		List<MissingPlatformData> gaps = new ArrayList<>();
		for (UnifiedStudentStats student : cohort) {
			for (PlatformId platform : platforms) {
				PlatformLookup lookup = student.lookup(platform);
				String reason = gapReason(lookup);
				if (reason != null) {
					gaps.add(new MissingPlatformData(
							student.rollNumber(),
							student.studentName(),
							platform,
							lookup == null ? null : lookup.username(),
							lookup == null ? LookupStatus.NOT_FETCHED : lookup.status(),
							reason));
				}
			}
		}
		return List.copyOf(gaps);
	}

	private String gapReason(PlatformLookup lookup) {
		if (lookup == null) {
			return "Platform statistics were not fetched";
		}
		if (lookup.status() != LookupStatus.SUCCESS) {
			return lookup.detail() == null ? "Platform statistics are unavailable" : lookup.detail();
		}
		SharedStats stats = lookup.stats();
		List<String> fields = new ArrayList<>();
		if (stats == null || stats.totalSolved() == null) {
			fields.add("problems solved");
		}
		if (stats == null || stats.currentRating() == null) {
			fields.add("rating");
		}
		if (stats == null || stats.contestParticipation() == null) {
			fields.add("contest participation");
		}
		if (fields.isEmpty()) {
			return null;
		}
		return "Unavailable: " + String.join(", ", fields);
	}

	private PlatformRanking ranking(PlatformId platform, List<UnifiedStudentStats> cohort) {
		List<UnifiedStudentStats> rated = cohort.stream()
				.filter(student -> rating(student, platform) != null)
				.sorted(Comparator
						.comparing((UnifiedStudentStats student) -> rating(student, platform)).reversed()
						.thenComparing(UnifiedStudentStats::studentName, String.CASE_INSENSITIVE_ORDER))
				.toList();
		List<RankedStudent> ranked = new ArrayList<>();
		Integer previousRating = null;
		int rank = 0;
		for (int index = 0; index < rated.size(); index++) {
			UnifiedStudentStats student = rated.get(index);
			Integer current = rating(student, platform);
			if (previousRating == null || !previousRating.equals(current)) {
				rank = index + 1;
				previousRating = current;
			}
			ranked.add(new RankedStudent(rank, student.rollNumber(), student.studentName(), current,
					solved(student, platform), contests(student, platform)));
		}
		return new PlatformRanking(platform, PlatformRanking.CRITERION, List.copyOf(ranked));
	}

	private Map<String, BestRank> bestRanks(List<PlatformRanking> rankings) {
		Map<String, BestRank> best = new LinkedHashMap<>();
		for (PlatformRanking ranking : rankings) {
			for (RankedStudent student : ranking.students()) {
				BestRank current = best.get(student.rollNumber());
				if (current == null || student.rank() < current.rank()) {
					best.put(student.rollNumber(), new BestRank(student.rank(), new ArrayList<>(List.of(ranking.platform()))));
				}
				else if (student.rank() == current.rank()) {
					current.platforms().add(ranking.platform());
				}
			}
		}
		return best;
	}

	private Map<String, Integer> rankedPlatformCounts(List<PlatformRanking> rankings) {
		Map<String, Integer> counts = new LinkedHashMap<>();
		for (PlatformRanking ranking : rankings) {
			for (RankedStudent student : ranking.students()) {
				counts.merge(student.rollNumber(), 1, Integer::sum);
			}
		}
		return counts;
	}

	private List<LeaderboardEntry> leaderboard(List<UnifiedStudentStats> cohort, Map<String, BestRank> bestRanks,
			Map<String, Integer> rankedPlatforms) {
		List<UnifiedStudentStats> ordered = new ArrayList<>(cohort);
		ordered.sort(Comparator
				.comparing((UnifiedStudentStats student) -> {
					BestRank best = bestRanks.get(student.rollNumber());
					return best == null ? null : best.rank();
				}, Comparator.nullsLast(Comparator.naturalOrder()))
				.thenComparing((UnifiedStudentStats student) -> rankedPlatforms.getOrDefault(student.rollNumber(), 0),
						Comparator.reverseOrder())
				.thenComparing(UnifiedStudentStats::studentName, String.CASE_INSENSITIVE_ORDER));

		List<LeaderboardEntry> entries = new ArrayList<>();
		Integer previousBest = null;
		int previousPlatforms = -1;
		int place = 0;
		int seenRanked = 0;
		for (UnifiedStudentStats student : ordered) {
			BestRank best = bestRanks.get(student.rollNumber());
			if (best == null) {
				entries.add(new LeaderboardEntry(null, student.rollNumber(), student.studentName(), null, List.of()));
				continue;
			}
			int platforms = rankedPlatforms.getOrDefault(student.rollNumber(), 0);
			seenRanked++;
			if (previousBest == null || previousBest != best.rank() || previousPlatforms != platforms) {
				place = seenRanked;
				previousBest = best.rank();
				previousPlatforms = platforms;
			}
			entries.add(new LeaderboardEntry(place, student.rollNumber(), student.studentName(), best.rank(),
					List.copyOf(best.platforms())));
		}
		return List.copyOf(entries);
	}

	private List<UnifiedStudentStats> sortStudents(List<UnifiedStudentStats> cohort, StatisticsQuery query) {
		SortField sort = query.sort() == null ? SortField.NAME : query.sort();
		SortDirection direction = query.direction() == null ? SortDirection.ASC : query.direction();
		Comparator<UnifiedStudentStats> comparator = switch (sort) {
			case NAME -> Comparator.comparing(UnifiedStudentStats::studentName, String.CASE_INSENSITIVE_ORDER);
			case RATING -> Comparator.comparing(
					(UnifiedStudentStats student) -> rating(student, query.platform()),
					direction == SortDirection.DESC ? Comparator.nullsLast(Comparator.reverseOrder()) : Comparator.nullsLast(Comparator.naturalOrder()));
			case SOLVED -> Comparator.comparing(
					(UnifiedStudentStats student) -> solved(student, query.platform()),
					direction == SortDirection.DESC ? Comparator.nullsLast(Comparator.reverseOrder()) : Comparator.nullsLast(Comparator.naturalOrder()));
		};
		if (sort == SortField.NAME && direction == SortDirection.DESC) {
			comparator = comparator.reversed();
		}
		if (sort != SortField.NAME) {
			comparator = comparator.thenComparing(UnifiedStudentStats::studentName, String.CASE_INSENSITIVE_ORDER);
		}
		return cohort.stream().sorted(comparator).toList();
	}

	private boolean matchesName(UnifiedStudentStats student, String nameContains) {
		if (nameContains == null || nameContains.isBlank()) {
			return true;
		}
		return student.studentName() != null
				&& student.studentName().toLowerCase(Locale.ROOT).contains(nameContains.trim().toLowerCase(Locale.ROOT));
	}

	private Integer solved(UnifiedStudentStats student, PlatformId platform) {
		SharedStats stats = stats(student, platform);
		return stats == null ? null : stats.totalSolved();
	}

	private Integer rating(UnifiedStudentStats student, PlatformId platform) {
		SharedStats stats = stats(student, platform);
		return stats == null ? null : stats.currentRating();
	}

	private Integer contests(UnifiedStudentStats student, PlatformId platform) {
		SharedStats stats = stats(student, platform);
		return stats == null ? null : stats.contestParticipation();
	}

	private SharedStats stats(UnifiedStudentStats student, PlatformId platform) {
		PlatformLookup lookup = student.lookup(platform);
		return lookup == null ? null : lookup.stats();
	}

	private List<String> rolls(List<UnifiedStudentStats> students) {
		return students.stream().map(UnifiedStudentStats::rollNumber).toList();
	}

	private List<String> names(List<UnifiedStudentStats> students) {
		return students.stream().map(UnifiedStudentStats::studentName).toList();
	}

	private record BestRank(int rank, List<PlatformId> platforms) {
	}
}
