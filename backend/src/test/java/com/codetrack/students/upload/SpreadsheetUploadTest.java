package com.codetrack.students.upload;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class SpreadsheetUploadTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void uploadsValidCsvWithStandardHeaders() throws Exception {
		String csv = """
				Roll Number,Student Name,Email,LeetCode Username,CodeChef Username,Codeforces Username
				CS101,Asha Rao,asha@example.com,asha_lc,asha_cc,asha_cf
				CS102,Rohan Das,rohan@example.com,rohan_lc,rohan_cc,rohan_cf
				""";
		MockMultipartFile file = new MockMultipartFile(
				"file",
				"students.csv",
				"text/csv",
				csv.getBytes(StandardCharsets.UTF_8));

		mockMvc.perform(multipart("/api/students/upload").file(file))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.fileName").value("students.csv"))
				.andExpect(jsonPath("$.fileType").value("CSV"))
				.andExpect(jsonPath("$.missingRequiredColumns", hasSize(0)))
				.andExpect(jsonPath("$.summary.totalRows").value(2))
				.andExpect(jsonPath("$.summary.validRows").value(2))
				.andExpect(jsonPath("$.summary.errorRows").value(0))
				.andExpect(jsonPath("$.summary.warningRows").value(0))
				.andExpect(jsonPath("$.summary.canConfirm").value(true))
				.andExpect(jsonPath("$.rows[0].rowNumber").value(2))
				.andExpect(jsonPath("$.rows[0].rollNumber").value("CS101"))
				.andExpect(jsonPath("$.rows[0].status").value("VALID"));
	}

	@Test
	void autoDetectsCommonHeaderVariationsAndBomAndSkipsBlankRows() throws Exception {
		String csv = "\uFEFFReg No,Full Name,E-Mail ID,LC Handle,CC_ID,CF Profile\n"
				+ "\n"
				+ "22CS001,Meera Nair,meera@college.edu,meera_lc,meera_cc,meera_cf\n"
				+ "22CS002,Vikram Sen,vikram@college.edu,,vikram_cc,\n";
		MockMultipartFile file = new MockMultipartFile(
				"file",
				"roster_varied.csv",
				"text/csv",
				csv.getBytes(StandardCharsets.UTF_8));

		mockMvc.perform(multipart("/api/students/upload").file(file))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.columnMapping.ROLL_NUMBER").value(0))
				.andExpect(jsonPath("$.columnMapping.STUDENT_NAME").value(1))
				.andExpect(jsonPath("$.columnMapping.EMAIL").value(2))
				.andExpect(jsonPath("$.columnMapping.LEETCODE_USERNAME").value(3))
				.andExpect(jsonPath("$.columnMapping.CODECHEF_USERNAME").value(4))
				.andExpect(jsonPath("$.columnMapping.CODEFORCES_USERNAME").value(5))
				.andExpect(jsonPath("$.summary.totalRows").value(2))
				.andExpect(jsonPath("$.summary.validRows").value(1))
				.andExpect(jsonPath("$.summary.warningRows").value(1))
				.andExpect(jsonPath("$.summary.missingUsernameRows").value(1))
				.andExpect(jsonPath("$.summary.errorRows").value(0))
				.andExpect(jsonPath("$.summary.canConfirm").value(true))
				.andExpect(jsonPath("$.rows[0].rowNumber").value(3))
				.andExpect(jsonPath("$.rows[1].rowNumber").value(4))
				.andExpect(jsonPath("$.rows[1].status").value("WARNING"));
	}

	@Test
	void uploadsValidXlsxWithMissingOptionalColumnsAndNumericIds() throws Exception {
		byte[] xlsx = buildXlsx(true);
		MockMultipartFile file = new MockMultipartFile(
				"file",
				"students.xlsx",
				"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
				xlsx);

		mockMvc.perform(multipart("/api/students/upload").file(file))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.fileType").value("XLSX"))
				.andExpect(jsonPath("$.sheetName").value("Batch A"))
				.andExpect(jsonPath("$.fileWarnings[0]", containsString("2 sheets")))
				.andExpect(jsonPath("$.rows[0].rollNumber").value("101"))
				.andExpect(jsonPath("$.rows[0].studentName").value("Neha Kapoor"))
				.andExpect(jsonPath("$.rows[1].status").value("WARNING"))
				.andExpect(jsonPath("$.summary.totalRows").value(2))
				.andExpect(jsonPath("$.summary.errorRows").value(0))
				.andExpect(jsonPath("$.summary.canConfirm").value(true));
	}

	@Test
	void flagsMissingRequiredFieldsDuplicatesInvalidEmailAndUrlHandle() throws Exception {
		String csv = """
				Roll Number,Student Name,Email,LeetCode Username,CodeChef Username,Codeforces Username
				CS101,Asha Rao,not-an-email,https://leetcode.com/asha,asha_cc,asha_cf
				cs101,Duplicate Asha,asha2@example.com,dup_lc,dup_cc,dup_cf
				,No Roll,noroll@example.com,nr_lc,nr_cc,nr_cf
				CS104,,noname@example.com,nn_lc,nn_cc,nn_cf
				""";
		MockMultipartFile file = new MockMultipartFile(
				"file",
				"invalid_rows.csv",
				"text/csv",
				csv.getBytes(StandardCharsets.UTF_8));

		mockMvc.perform(multipart("/api/students/upload").file(file))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.summary.totalRows").value(4))
				.andExpect(jsonPath("$.summary.errorRows").value(3))
				.andExpect(jsonPath("$.summary.duplicateRollNumbers").value(1))
				.andExpect(jsonPath("$.summary.canConfirm").value(false))
				.andExpect(jsonPath("$.rows[0].issues[*].code", hasItem("INVALID_EMAIL")))
				.andExpect(jsonPath("$.rows[0].issues[*].code", hasItem("HANDLE_LOOKS_LIKE_URL")))
				.andExpect(jsonPath("$.rows[0].issues[*].code", hasItem("DUPLICATE_ROLL_NUMBER_ORIGINAL")))
				.andExpect(jsonPath("$.rows[1].issues[*].code", hasItem("DUPLICATE_ROLL_NUMBER")))
				.andExpect(jsonPath("$.rows[2].issues[*].code", hasItem("MISSING_ROLL_NUMBER")))
				.andExpect(jsonPath("$.rows[3].issues[*].code", hasItem("MISSING_STUDENT_NAME")));
	}

	@Test
	void allowsManualColumnMappingOverrideWhenDetectionFails() throws Exception {
		String csv = """
				ColA,ColB,ColC
				R-01,Kiran Joshi,kiran_lc
				R-02,Dev Patel,dev_lc
				""";
		MockMultipartFile file = new MockMultipartFile(
				"file",
				"custom_headers.csv",
				"text/csv",
				csv.getBytes(StandardCharsets.UTF_8));

		mockMvc.perform(multipart("/api/students/upload").file(file))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.missingRequiredColumns", hasSize(2)))
				.andExpect(jsonPath("$.summary.canConfirm").value(false));

		String mappingJson = """
				{"ROLL_NUMBER":0,"STUDENT_NAME":1,"LEETCODE_USERNAME":2}
				""";

		mockMvc.perform(multipart("/api/students/upload").file(file).param("mapping", mappingJson))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.missingRequiredColumns", hasSize(0)))
				.andExpect(jsonPath("$.rows[0].rollNumber").value("R-01"))
				.andExpect(jsonPath("$.rows[0].studentName").value("Kiran Joshi"))
				.andExpect(jsonPath("$.rows[0].leetcodeUsername").value("kiran_lc"))
				.andExpect(jsonPath("$.summary.canConfirm").value(true));
	}

	@Test
	void rejectsDuplicateColumnMappingOverride() throws Exception {
		String csv = "Roll Number,Student Name\nCS1,Alice\n";
		MockMultipartFile file = new MockMultipartFile("file", "a.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
		String mappingJson = """
				{"ROLL_NUMBER":0,"STUDENT_NAME":0}
				""";

		mockMvc.perform(multipart("/api/students/upload").file(file).param("mapping", mappingJson))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message", containsString("mapped to both")));
	}

	@Test
	void rejectsUnsupportedFileExtensionsAndEmptyFiles() throws Exception {
		MockMultipartFile txtFile = new MockMultipartFile(
				"file", "students.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8));
		mockMvc.perform(multipart("/api/students/upload").file(txtFile))
				.andExpect(status().isUnsupportedMediaType());

		MockMultipartFile xlsFile = new MockMultipartFile(
				"file", "students.xls", "application/vnd.ms-excel", "old".getBytes(StandardCharsets.UTF_8));
		mockMvc.perform(multipart("/api/students/upload").file(xlsFile))
				.andExpect(status().isUnsupportedMediaType());

		MockMultipartFile emptyFile = new MockMultipartFile("file", "empty.csv", "text/csv", new byte[0]);
		mockMvc.perform(multipart("/api/students/upload").file(emptyFile))
				.andExpect(status().isBadRequest());
	}

	@Test
	void rejectsSpoofedXlsxAndSpoofedCsvAndOversizedFiles() throws Exception {
		MockMultipartFile fakeXlsx = new MockMultipartFile(
				"file", "fake.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
				"not really an excel file".getBytes(StandardCharsets.UTF_8));
		mockMvc.perform(multipart("/api/students/upload").file(fakeXlsx))
				.andExpect(status().isBadRequest());

		MockMultipartFile randomZipAsXlsx = new MockMultipartFile(
				"file", "random.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
				buildPlainZip());
		mockMvc.perform(multipart("/api/students/upload").file(randomZipAsXlsx))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message", containsString("workbook structure")));

		MockMultipartFile xlsxAsCsv = new MockMultipartFile(
				"file", "renamed.csv", "text/csv", buildXlsx(false));
		mockMvc.perform(multipart("/api/students/upload").file(xlsxAsCsv))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message", containsString("XLSX/ZIP")));

		byte[] oversized = new byte[5 * 1024 * 1024 + 1024];
		MockMultipartFile bigFile = new MockMultipartFile("file", "big.csv", "text/csv", oversized);
		mockMvc.perform(multipart("/api/students/upload").file(bigFile))
				.andExpect(status().isPayloadTooLarge());
	}

	private static byte[] buildXlsx(boolean includeSecondSheet) throws Exception {
		try (XSSFWorkbook workbook = new XSSFWorkbook();
				ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			Sheet sheet = workbook.createSheet("Batch A");
			Row header = sheet.createRow(0);
			header.createCell(0).setCellValue("Roll No");
			header.createCell(1).setCellValue("Student Name");
			header.createCell(2).setCellValue("Email");
			header.createCell(3).setCellValue("LeetCode");

			Row row1 = sheet.createRow(1);
			row1.createCell(0).setCellValue(101);
			row1.createCell(1).setCellValue("Neha Kapoor");
			row1.createCell(2).setCellValue("neha@example.com");
			row1.createCell(3).setCellValue("neha_lc");

			Row row2 = sheet.createRow(2);
			row2.createCell(0).setCellValue(102);
			row2.createCell(1).setCellValue("Arjun Verma");
			row2.createCell(2).setCellValue("arjun@example.com");
			row2.createCell(3).setCellValue("");

			if (includeSecondSheet) {
				workbook.createSheet("Notes").createRow(0).createCell(0).setCellValue("Extra sheet");
			}
			workbook.write(out);
			return out.toByteArray();
		}
	}

	private static byte[] buildPlainZip() throws Exception {
		try (ByteArrayOutputStream out = new ByteArrayOutputStream();
				ZipOutputStream zip = new ZipOutputStream(out)) {
			zip.putNextEntry(new ZipEntry("hello.txt"));
			zip.write("hi".getBytes(StandardCharsets.UTF_8));
			zip.closeEntry();
			zip.finish();
			return out.toByteArray();
		}
	}
}
