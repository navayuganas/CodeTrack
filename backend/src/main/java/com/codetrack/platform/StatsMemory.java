package com.codetrack.platform;

import java.util.List;

import org.springframework.stereotype.Component;

import com.codetrack.stats.UnifiedStudentStats;

@Component
public class StatsMemory {

	private List<UnifiedStudentStats> students = List.of();

	public synchronized List<UnifiedStudentStats> snapshot() {
		return students;
	}

	public synchronized void replace(List<UnifiedStudentStats> incoming) {
		students = List.copyOf(incoming);
	}

	public synchronized void clear() {
		students = List.of();
	}
}
