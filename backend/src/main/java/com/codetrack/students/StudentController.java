package com.codetrack.students;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/students")
public class StudentController {

	private final StudentRoster roster;
	private final com.codetrack.platform.StatsMemory statsMemory;

	public StudentController(StudentRoster roster, com.codetrack.platform.StatsMemory statsMemory) {
		this.roster = roster;
		this.statsMemory = statsMemory;
	}

	@PutMapping
	public List<StudentProfile> replace(@Valid @RequestBody StudentRosterRequest request) {
		List<StudentProfile> profiles = request.students().stream().map(StudentInput::toProfile).toList();
		roster.replace(profiles);
		statsMemory.clear();
		return roster.snapshot();
	}

	@GetMapping
	public List<StudentProfile> current() {
		return roster.snapshot();
	}
}
