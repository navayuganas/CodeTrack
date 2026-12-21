package com.codetrack.students.upload;

import java.util.EnumMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/students")
public class SpreadsheetUploadController {

	private final SpreadsheetReader reader;
	private final SpreadsheetValidationService validationService;
	private final ObjectMapper objectMapper;

	public SpreadsheetUploadController(
			SpreadsheetReader reader,
			SpreadsheetValidationService validationService,
			ObjectMapper objectMapper) {
		this.reader = reader;
		this.validationService = validationService;
		this.objectMapper = objectMapper;
	}

	@PostMapping(path = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public SpreadsheetPreviewResponse upload(
			@RequestParam("file") MultipartFile file,
			@RequestParam(value = "candidateId", required = false) String candidateId,
			@RequestParam(value = "sheetIndex", required = false) Integer sheetIndex,
			@RequestParam(value = "headerRow", required = false) Integer headerRow,
			@RequestParam(value = "startColumn", required = false) Integer startColumn,
			@RequestParam(value = "endColumn", required = false) Integer endColumn,
			@RequestParam(value = "mapping", required = false) String mappingJson) {

		WorkbookSnapshot workbook = reader.readWorkbook(file);
		Map<SpreadsheetField, Integer> overrides = parseMappingOverrides(mappingJson);
		return validationService.analyzeAndValidate(
				workbook,
				candidateId,
				sheetIndex,
				headerRow,
				startColumn,
				endColumn,
				overrides);
	}

	private Map<SpreadsheetField, Integer> parseMappingOverrides(String mappingJson) {
		if (mappingJson == null || mappingJson.isBlank()) {
			return null;
		}
		try {
			Map<String, Integer> raw = objectMapper.readValue(mappingJson, new TypeReference<>() {
			});
			Map<SpreadsheetField, Integer> result = new EnumMap<>(SpreadsheetField.class);
			for (Map.Entry<String, Integer> entry : raw.entrySet()) {
				SpreadsheetField field = SpreadsheetField.valueOf(entry.getKey());
				result.put(field, entry.getValue());
			}
			return result;
		} catch (JsonProcessingException | IllegalArgumentException ex) {
			throw new SpreadsheetUploadException(
					HttpStatus.BAD_REQUEST,
					"Invalid column mapping JSON provided.",
					ex);
		}
	}
}
