package com.codetrack.students;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

public record StudentRosterRequest(@NotEmpty List<@Valid StudentInput> students) {
}
