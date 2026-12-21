package com.codetrack.stats;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.codetrack.platform.LookupStatus;
import com.codetrack.platform.PlatformId;
import com.codetrack.platform.PlatformLookup;
import com.codetrack.platform.SharedStats;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StatisticsCalculatorTest {

	private final StatisticsCalculator calculator = new StatisticsCalculator();

	@Test
	void excludesUnknownSolvedCountsFromTotalsAndAverages() {
		UnifiedStudentStats known = student("CS1", "Ada", success(PlatformId.CODEFORCES, "ada", 4, 1500, 2));
		UnifiedStudentStats unknown = student("CS2", "Bea", success(PlatformId.CODEFORCES, "bea", null, 1200, 1));
		UnifiedStudentStats realZero = student("CS3", "Cy", success(PlatformId.CODEFORCES, "cy", 0, null, 0));

		StatisticsReport report = calculator.calculate(List.of(known, unknown, realZero),
				new StatisticsQuery(null, PlatformId.CODEFORCES, SortField.SOLVED, SortDirection.ASC));

		PlatformProblemSummary codeforces = report.problemsByPlatform().get(0);
		assertThat(codeforces.totalSolved()).isEqualTo(4);
		assertThat(codeforces.studentsWithKnownCount()).isEqualTo(2);
		assertThat(codeforces.studentsExcluded()).isEqualTo(1);
		assertThat(codeforces.averageSolved()).isEqualByComparingTo(new BigDecimal("2.00"));
		assertThat(report.students()).extracting(UnifiedStudentStats::rollNumber).containsExactly("CS3", "CS1", "CS2");
	}

	@Test
	void countsDuplicateRollNumbersOnceAndKeepsTheFirstRecord() {
		UnifiedStudentStats first = student("CS1", "Ada", success(PlatformId.CODEFORCES, "ada", 3, 1600, 1));
		UnifiedStudentStats duplicate = student("CS1", "Ada Copy", success(PlatformId.CODEFORCES, "ada", 99, 3000, 40));

		StatisticsReport report = calculator.calculate(List.of(first, duplicate), StatisticsQuery.defaults());

		assertThat(report.totalStudents()).isEqualTo(1);
		assertThat(report.duplicateRollNumbersIgnored()).containsExactly("CS1");
		assertThat(summary(report, PlatformId.CODEFORCES).totalSolved()).isEqualTo(3);
		assertThat(report.highestRatedByPlatform())
				.filteredOn(entry -> entry.platform() == PlatformId.CODEFORCES)
				.singleElement()
				.extracting(HighestRated::rating)
				.isEqualTo(1600);
	}

	@Test
	void ignoresMissingRatingsAndContestCountsInsteadOfTreatingThemAsZero() {
		UnifiedStudentStats rated = student("CS1", "Ada",
				PlatformLookup.notProvided(PlatformId.CODEFORCES),
				success(PlatformId.LEETCODE, "ada", 10, 1800, null),
				PlatformLookup.notProvided(PlatformId.CODECHEF));
		UnifiedStudentStats unrated = student("CS2", "Bea",
				PlatformLookup.notProvided(PlatformId.CODEFORCES),
				success(PlatformId.LEETCODE, "bea", 50, null, 3),
				PlatformLookup.notProvided(PlatformId.CODECHEF));
		UnifiedStudentStats noContests = student("CS3", "Cy",
				PlatformLookup.notProvided(PlatformId.CODEFORCES),
				success(PlatformId.LEETCODE, "cy", 1, 1400, 0),
				PlatformLookup.notProvided(PlatformId.CODECHEF));

		StatisticsReport report = calculator.calculate(List.of(rated, unrated, noContests), StatisticsQuery.defaults());

		HighestRated highest = report.highestRatedByPlatform().stream()
				.filter(entry -> entry.platform() == PlatformId.LEETCODE)
				.findFirst()
				.orElseThrow();
		assertThat(highest.rating()).isEqualTo(1800);
		assertThat(highest.rollNumbers()).containsExactly("CS1");

		ContestLeaders contests = report.mostContestParticipationByPlatform().stream()
				.filter(entry -> entry.platform() == PlatformId.CODECHEF)
				.findFirst()
				.orElseThrow();
		assertThat(contests.contestParticipation()).isNull();
		assertThat(contests.rollNumbers()).isEmpty();

		ContestLeaders leetcodeContests = report.mostContestParticipationByPlatform().stream()
				.filter(entry -> entry.platform() == PlatformId.LEETCODE)
				.findFirst()
				.orElseThrow();
		assertThat(leetcodeContests.contestParticipation()).isEqualTo(3);
		assertThat(leetcodeContests.rollNumbers()).containsExactly("CS2");

		PlatformRanking ranking = ranking(report, PlatformId.LEETCODE);
		assertThat(ranking.students()).extracting(RankedStudent::rollNumber).containsExactly("CS1", "CS3");
		assertThat(ranking.students()).extracting(RankedStudent::rank).containsExactly(1, 2);
	}

	@Test
	void ranksTiesAndBuildsLeaderboardFromBestPlatformRankOnly() {
		UnifiedStudentStats ada = student("CS1", "Ada",
				success(PlatformId.CODEFORCES, "ada", 8, 1800, 4),
				unavailable(PlatformId.LEETCODE, "ada"),
				unavailable(PlatformId.CODECHEF, "ada"));
		UnifiedStudentStats grace = student("CS2", "Grace",
				success(PlatformId.CODEFORCES, "grace", 5, 1500, 2),
				unavailable(PlatformId.LEETCODE, "grace"),
				success(PlatformId.CODECHEF, "grace", 7, 2000, 6));
		UnifiedStudentStats bea = student("CS3", "Bea",
				unavailable(PlatformId.CODEFORCES, "bea"),
				unavailable(PlatformId.LEETCODE, "bea"),
				unavailable(PlatformId.CODECHEF, "bea"));
		UnifiedStudentStats tied = student("CS4", "Amy",
				success(PlatformId.CODEFORCES, "amy", 1, 1800, 1),
				unavailable(PlatformId.LEETCODE, "amy"),
				unavailable(PlatformId.CODECHEF, "amy"));

		StatisticsReport report = calculator.calculate(List.of(ada, grace, bea, tied), StatisticsQuery.defaults());

		assertThat(ranking(report, PlatformId.CODEFORCES).students()).extracting(RankedStudent::rollNumber, RankedStudent::rank)
				.containsExactly(
						org.assertj.core.groups.Tuple.tuple("CS1", 1),
						org.assertj.core.groups.Tuple.tuple("CS4", 1),
						org.assertj.core.groups.Tuple.tuple("CS2", 3));
		assertThat(summary(report, PlatformId.CODEFORCES).totalSolved()).isEqualTo(14);
		assertThat(summary(report, PlatformId.CODECHEF).totalSolved()).isEqualTo(7);
		assertThat(report.leaderboardCriterion()).isEqualTo(StatisticsReport.LEADERBOARD_CRITERION);
		assertThat(report.leaderboard()).extracting(LeaderboardEntry::rollNumber, LeaderboardEntry::place, LeaderboardEntry::bestPlatformRank)
				.containsExactly(
						org.assertj.core.groups.Tuple.tuple("CS2", 1, 1),
						org.assertj.core.groups.Tuple.tuple("CS1", 2, 1),
						org.assertj.core.groups.Tuple.tuple("CS4", 2, 1),
						org.assertj.core.groups.Tuple.tuple("CS3", null, null));
		assertThat(report.missingOrUnavailable()).extracting(MissingPlatformData::rollNumber, MissingPlatformData::platform)
				.contains(org.assertj.core.groups.Tuple.tuple("CS3", PlatformId.CODEFORCES),
						org.assertj.core.groups.Tuple.tuple("CS1", PlatformId.LEETCODE));
	}

	@Test
	void filtersByNameAndRejectsRatingSortWithoutAPlatform() {
		UnifiedStudentStats ada = student("CS1", "Ada Lovelace", success(PlatformId.CODEFORCES, "ada", 2, 1000, 1));
		UnifiedStudentStats grace = student("CS2", "Grace Hopper", success(PlatformId.CODEFORCES, "grace", 9, 1100, 1));

		StatisticsReport filtered = calculator.calculate(List.of(ada, grace),
				new StatisticsQuery("ada", null, SortField.NAME, SortDirection.DESC));

		assertThat(filtered.totalStudents()).isEqualTo(1);
		assertThat(filtered.students()).extracting(UnifiedStudentStats::rollNumber).containsExactly("CS1");

		assertThatThrownBy(() -> calculator.calculate(List.of(ada),
				new StatisticsQuery(null, null, SortField.RATING, SortDirection.DESC)))
				.isInstanceOf(InvalidAnalyticsQueryException.class);
	}

	private PlatformProblemSummary summary(StatisticsReport report, PlatformId platform) {
		return report.problemsByPlatform().stream()
				.filter(entry -> entry.platform() == platform)
				.findFirst()
				.orElseThrow();
	}

	private PlatformRanking ranking(StatisticsReport report, PlatformId platform) {
		return report.rankings().stream()
				.filter(entry -> entry.platform() == platform)
				.findFirst()
				.orElseThrow();
	}

	private UnifiedStudentStats student(String rollNumber, String name, PlatformLookup codeforces) {
		return student(rollNumber, name, codeforces, PlatformLookup.notProvided(PlatformId.LEETCODE),
				PlatformLookup.notProvided(PlatformId.CODECHEF));
	}

	private UnifiedStudentStats student(String rollNumber, String name, PlatformLookup codeforces, PlatformLookup leetcode,
			PlatformLookup codechef) {
		return new UnifiedStudentStats(rollNumber, name, null, leetcode, codechef, codeforces);
	}

	private PlatformLookup success(PlatformId platform, String username, Integer solved, Integer rating, Integer contests) {
		return new PlatformLookup(platform, username, LookupStatus.SUCCESS, null, Instant.parse("2026-12-21T00:00:00Z"), false,
				new SharedStats(solved, null, null, null, rating, null, contests, List.of()), null);
	}

	private PlatformLookup unavailable(PlatformId platform, String username) {
		return new PlatformLookup(platform, username, LookupStatus.UNAVAILABLE, "Platform statistics are unavailable",
				Instant.parse("2026-12-21T00:00:00Z"), false, SharedStats.unavailable(), null);
	}
}
