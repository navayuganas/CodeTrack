package com.codetrack.students.upload;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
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
				"file", "students.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

		mockMvc.perform(multipart("/api/students/upload").file(file))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.fileName").value("students.csv"))
				.andExpect(jsonPath("$.fileType").value("CSV"))
				.andExpect(jsonPath("$.detectionStatus").value("RECOMMENDED"))
				.andExpect(jsonPath("$.missingRequiredColumns", hasSize(0)))
				.andExpect(jsonPath("$.summary.totalRows").value(2))
				.andExpect(jsonPath("$.summary.validRows").value(2))
				.andExpect(jsonPath("$.summary.errorRows").value(0))
				.andExpect(jsonPath("$.summary.canConfirm").value(true))
				.andExpect(jsonPath("$.rows[0].rowNumber").value(2))
				.andExpect(jsonPath("$.rows[0].rollNumber").value("CS101"));
	}

	@Test
	void detectsCsvHeaderAfterTitleRowsAndBlankRowsWithBom() throws Exception {
		String csv = "\uFEFFABC Institute of Technology\n"
				+ "Department of CSE — Coding Tracker\n"
				+ "\n"
				+ "Reg.No,Full Name,Mail ID,LC ID,CC ID,CF ID\n"
				+ "00101,Meera Nair,meera@college.edu,meera_lc,meera_cc,meera_cf\n"
				+ "00102,Vikram Sen,vikram@college.edu,,vikram_cc,\n";
		MockMultipartFile file = new MockMultipartFile(
				"file", "title_rows.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

		mockMvc.perform(multipart("/api/students/upload").file(file))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.selectedHeaderRowNumber").value(4))
				.andExpect(jsonPath("$.detectionStatus").value("RECOMMENDED"))
				.andExpect(jsonPath("$.summary.totalRows").value(2))
				.andExpect(jsonPath("$.summary.validRows").value(1))
				.andExpect(jsonPath("$.summary.warningRows").value(1))
				.andExpect(jsonPath("$.summary.errorRows").value(0))
				.andExpect(jsonPath("$.rows[0].rollNumber").value("00101"))
				.andExpect(jsonPath("$.rows[1].rollNumber").value("00102"));
	}

	@Test
	void discoversRosterInMiddleWorksheetSkippingIndexSheetAndMergedBanners() throws Exception {
		byte[] xlsx = buildMiddleSheetWorkbook();
		MockMultipartFile file = new MockMultipartFile(
				"file",
				"college_export.xlsx",
				"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
				xlsx);

		mockMvc.perform(multipart("/api/students/upload").file(file))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.sheets", hasSize(3)))
				.andExpect(jsonPath("$.sheetName").value("CSE_Section_B"))
				.andExpect(jsonPath("$.selectedHeaderRowNumber").value(4))
				.andExpect(jsonPath("$.detectionStatus").value("RECOMMENDED"))
				.andExpect(jsonPath("$.summary.totalRows").value(2))
				.andExpect(jsonPath("$.summary.validRows").value(2))
				.andExpect(jsonPath("$.summary.canConfirm").value(true))
				.andExpect(jsonPath("$.rows[0].rollNumber").value("0042"))
				.andExpect(jsonPath("$.rows[0].studentName").value("Priya Sharma"))
				.andExpect(jsonPath("$.rows[1].rollNumber").value("221011004501"));
	}

	@Test
	void discoversRosterInLastWorksheetWithReversedColumnOrder() throws Exception {
		byte[] xlsx = buildLastSheetReversedColumns();
		MockMultipartFile file = new MockMultipartFile(
				"file",
				"last_sheet.xlsx",
				"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
				xlsx);

		mockMvc.perform(multipart("/api/students/upload").file(file))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.sheetName").value("Final_Batch"))
				.andExpect(jsonPath("$.detectionStatus").value("RECOMMENDED"))
				.andExpect(jsonPath("$.rows[0].rollNumber").value("AD201"))
				.andExpect(jsonPath("$.rows[0].studentName").value("Kavya Menon"))
				.andExpect(jsonPath("$.rows[0].codeforcesUsername").value("kavya_cf"))
				.andExpect(jsonPath("$.summary.totalRows").value(2))
				.andExpect(jsonPath("$.summary.canConfirm").value(true));
	}

	@Test
	void surfacesMultipleCandidatesWhenTwoWorksheetsHaveSimilarRosters() throws Exception {
		byte[] xlsx = buildTwoCandidateSheets();
		MockMultipartFile file = new MockMultipartFile(
				"file",
				"two_batches.xlsx",
				"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
				xlsx);

		mockMvc.perform(multipart("/api/students/upload").file(file))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.detectionStatus").value("MULTIPLE_CANDIDATES"))
				.andExpect(jsonPath("$.selectionRequired").value(true))
				.andExpect(jsonPath("$.candidates", hasSize(greaterThanOrEqualTo(2))))
				.andExpect(jsonPath("$.summary.canConfirm").value(false));
	}

	@Test
	void detectsMultipleStackedTablesInsideSingleWorksheetAndAllowsSelection() throws Exception {
		byte[] xlsx = buildTwoStackedTablesInOneSheet();
		MockMultipartFile file = new MockMultipartFile(
				"file",
				"stacked_tables.xlsx",
				"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
				xlsx);

		mockMvc.perform(multipart("/api/students/upload").file(file))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.candidates", hasSize(greaterThanOrEqualTo(2))));

		mockMvc.perform(multipart("/api/students/upload").file(file).param("sheetIndex", "0").param("headerRow", "8"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.selectedHeaderRowNumber").value(8))
				.andExpect(jsonPath("$.rows[0].rollNumber").value("B101"))
				.andExpect(jsonPath("$.rows[0].studentName").value("Sita Verma"));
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
				"file", "invalid_rows.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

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
				"file", "custom_headers.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

		mockMvc.perform(multipart("/api/students/upload").file(file))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.detectionStatus").value("MANUAL_REQUIRED"))
				.andExpect(jsonPath("$.missingRequiredColumns", hasSize(2)))
				.andExpect(jsonPath("$.summary.canConfirm").value(false));

		String mappingJson = """
				{"ROLL_NUMBER":0,"STUDENT_NAME":1,"LEETCODE_USERNAME":2}
				""";

		mockMvc.perform(multipart("/api/students/upload").file(file)
						.param("sheetIndex", "0")
						.param("headerRow", "1")
						.param("mapping", mappingJson))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.missingRequiredColumns", hasSize(0)))
				.andExpect(jsonPath("$.rows[0].rollNumber").value("R-01"))
				.andExpect(jsonPath("$.rows[0].studentName").value("Kiran Joshi"))
				.andExpect(jsonPath("$.rows[0].leetcodeUsername").value("kiran_lc"))
				.andExpect(jsonPath("$.summary.canConfirm").value(true));
	}

	@Test
	void rejectsUnsupportedCorruptedSpoofedAndOversizedFiles() throws Exception {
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
				"file", "renamed.csv", "text/csv", buildLastSheetReversedColumns());
		mockMvc.perform(multipart("/api/students/upload").file(xlsxAsCsv))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message", containsString("XLSX/ZIP")));

		byte[] oversized = new byte[5 * 1024 * 1024 + 1024];
		MockMultipartFile bigFile = new MockMultipartFile("file", "big.csv", "text/csv", oversized);
		mockMvc.perform(multipart("/api/students/upload").file(bigFile))
				.andExpect(status().isPayloadTooLarge());
	}

	private static byte[] buildMiddleSheetWorkbook() throws Exception {
		try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			// Sheet 0: Cover/Index sheet
			Sheet index = wb.createSheet("INDEX");
			index.createRow(0).createCell(0).setCellValue("Annual Coding Performance Report");
			index.createRow(1).createCell(0).setCellValue("Prepared by Placement Cell");
			index.createRow(2).createCell(0).setCellValue("See CSE_Section_B for student handles");

			// Sheet 1: Actual roster starting at row 4 with merged banner, leading zeros, large numeric ID, summary row
			Sheet roster = wb.createSheet("CSE_Section_B");
			Row banner = roster.createRow(0);
			banner.createCell(0).setCellValue("XYZ University — CSE Coding Tracker");
			roster.addMergedRegion(new CellRangeAddress(0, 0, 0, 6));
			roster.createRow(1).createCell(0).setCellValue("Batch 2022-2026");
			// Row 3 (index 2) is intentionally blank

			Row header = roster.createRow(3);
			header.createCell(0).setCellValue("S.No"); // Extra column
			header.createCell(1).setCellValue("Reg No");
			header.createCell(2).setCellValue("Student\nName");
			header.createCell(3).setCellValue("E-mail");
			header.createCell(4).setCellValue("LeetCode ID");
			header.createCell(5).setCellValue("CodeChef ID");
			header.createCell(6).setCellValue("Codeforces ID");

			CellStyle paddedStyle = wb.createCellStyle();
			paddedStyle.setDataFormat(wb.createDataFormat().getFormat("0000"));

			Row r1 = roster.createRow(4);
			r1.createCell(0).setCellValue(1);
			Cell roll1 = r1.createCell(1);
			roll1.setCellValue(42);
			roll1.setCellStyle(paddedStyle);
			r1.createCell(2).setCellValue("Priya Sharma");
			r1.createCell(3).setCellValue("priya@xyz.edu");
			r1.createCell(4).setCellValue("priya_lc");
			r1.createCell(5).setCellValue("priya_cc");
			r1.createCell(6).setCellValue("priya_cf");

			Row r2 = roster.createRow(5);
			r2.createCell(0).setCellValue(2);
			r2.createCell(1).setCellValue(221011004501d); // Large numeric reg no (must not become scientific notation)
			r2.createCell(2).setCellValue("Arjun Mehta");
			r2.createCell(3).setCellValue("arjun@xyz.edu");
			r2.createCell(4).setCellValue("arjun_lc");
			r2.createCell(5).setCellValue("arjun_cc");
			r2.createCell(6).setCellValue("arjun_cf");

			Row summary = roster.createRow(6);
			summary.createCell(0).setCellValue("Total");
			summary.createCell(1).setCellValue(2);

			// Sheet 2: Notes sheet
			Sheet notes = wb.createSheet("Legend");
			notes.createRow(0).createCell(0).setCellValue("Notes");

			wb.write(out);
			return out.toByteArray();
		}
	}

	private static byte[] buildLastSheetReversedColumns() throws Exception {
		try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			wb.createSheet("Instructions").createRow(0).createCell(0).setCellValue("Do not edit");
			Sheet last = wb.createSheet("Final_Batch");
			Row h = last.createRow(0);
			h.createCell(0).setCellValue("CF Handle");
			h.createCell(1).setCellValue("Full Name");
			h.createCell(2).setCellValue("Admission Number");
			h.createCell(3).setCellValue("Email");
			h.createCell(4).setCellValue("LC Handle");
			h.createCell(5).setCellValue("CC Handle");

			Row r1 = last.createRow(1);
			r1.createCell(0).setCellValue("kavya_cf");
			r1.createCell(1).setCellValue("Kavya Menon");
			r1.createCell(2).setCellValue("AD201");
			r1.createCell(3).setCellValue("kavya@college.edu");
			r1.createCell(4).setCellValue("kavya_lc");
			r1.createCell(5).setCellValue("kavya_cc");

			Row r2 = last.createRow(2);
			r2.createCell(0).setCellValue("nikhil_cf");
			r2.createCell(1).setCellValue("Nikhil Rao");
			r2.createCell(2).setCellValue("AD202");
			r2.createCell(3).setCellValue("nikhil@college.edu");
			r2.createCell(4).setCellValue("nikhil_lc");
			r2.createCell(5).setCellValue("nikhil_cc");

			wb.write(out);
			return out.toByteArray();
		}
	}

	private static byte[] buildTwoCandidateSheets() throws Exception {
		try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			for (String name : new String[] { "Batch_A", "Batch_B" }) {
				Sheet s = wb.createSheet(name);
				Row h = s.createRow(0);
				h.createCell(0).setCellValue("Roll No");
				h.createCell(1).setCellValue("Student Name");
				h.createCell(2).setCellValue("Email");
				h.createCell(3).setCellValue("LeetCode");

				for (int i = 1; i <= 3; i++) {
					Row r = s.createRow(i);
					r.createCell(0).setCellValue(name + "-" + i);
					r.createCell(1).setCellValue("Student " + i);
					r.createCell(2).setCellValue("s" + i + "@example.com");
					r.createCell(3).setCellValue("user_" + i);
				}
			}
			wb.write(out);
			return out.toByteArray();
		}
	}

	private static byte[] buildTwoStackedTablesInOneSheet() throws Exception {
		try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			Sheet s = wb.createSheet("Combined");
			Row h1 = s.createRow(0);
			h1.createCell(0).setCellValue("Roll No");
			h1.createCell(1).setCellValue("Student Name");
			h1.createCell(2).setCellValue("LeetCode");

			Row a1 = s.createRow(1);
			a1.createCell(0).setCellValue("A101");
			a1.createCell(1).setCellValue("Ram Kumar");
			a1.createCell(2).setCellValue("ram_lc");

			// Blank gap (rows 3-7)
			Row h2 = s.createRow(7); // row 8 (1-based)
			h2.createCell(0).setCellValue("Roll No");
			h2.createCell(1).setCellValue("Student Name");
			h2.createCell(2).setCellValue("LeetCode");

			Row b1 = s.createRow(8);
			b1.createCell(0).setCellValue("B101");
			b1.createCell(1).setCellValue("Sita Verma");
			b1.createCell(2).setCellValue("sita_lc");

			wb.write(out);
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
