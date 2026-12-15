package com.onlineinternshipin.test;

import com.onlineinternshipin.model.TestSeries;
import com.onlineinternshipin.model.TestQuestion;
import com.onlineinternshipin.model.TestAttempt;
import com.onlineinternshipin.service.ExcelQuestionImportService;
import com.onlineinternshipin.service.TestAttemptHistoryPdfService;
import com.onlineinternshipin.service.TestMediaStorageService;
import com.onlineinternshipin.service.TestScoreReportPdfService;
import com.onlineinternshipin.model.User;
import com.onlineinternshipin.utility.TestQuestionData;
import com.onlineinternshipin.utility.TestQuestionFormBuilder;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.ClientAnchor;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import javax.servlet.ServletContext;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.awt.image.BufferedImage;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

public final class TestSeriesQuestionDataTest {
    private TestSeriesQuestionDataTest() {
    }

    public static void main(String[] args) throws Exception {
        testSeriesQuestionCountDefaultsToFortyAndCanBeChanged();
        testQuestionFormBuilderSupportsAllManualTypes();
        testEightQuestionTypesAndPartialCredit();
        testAnswerReviewUsesHumanReadableLabels();
        testStudentPayloadDoesNotExposeGradingFields();
        testMediaStorageStaysOutsideWebRoot();
        testExcelQuestionImportGroupsAndPreservesAnswers();
        testScoreReportPdfIncludesAttemptAndResult();
        testHistoryReportPdfIncludesAllAttemptsAcrossPages();
        System.out.println("TestSeriesQuestionDataTest: all checks passed.");
    }

    private static void testExcelQuestionImportGroupsAndPreservesAnswers() throws Exception {
        Path storageRoot = Files.createTempDirectory("excel-import-media-");
        ExcelQuestionImportService.ImportResult result = null;
        try {
            XSSFWorkbook workbook = new XSSFWorkbook();
            createMcqSheet(workbook, "Single_MCQ", "Correct_Option", "Q1", "Single question", "B", false);
            Row reviewQuestion = workbook.getSheet("Single_MCQ").createRow(2);
            reviewQuestion.createCell(0).setCellValue("Q9");
            reviewQuestion.createCell(1).setCellValue("This duplicate needs review");
            reviewQuestion.createCell(2).setCellValue(4);
            reviewQuestion.createCell(3).setCellValue("Alpha");
            reviewQuestion.createCell(4).setCellValue("Beta");
            reviewQuestion.createCell(5).setCellValue("Gamma");
            reviewQuestion.createCell(6).setCellValue("Delta");
            reviewQuestion.createCell(14).setCellValue("A");
            Row invalidQuestion = workbook.getSheet("Single_MCQ").createRow(3);
            invalidQuestion.createCell(0).setCellValue("Q10");
            invalidQuestion.createCell(1).setCellValue("Invalid answer reference");
            invalidQuestion.createCell(2).setCellValue(4);
            invalidQuestion.createCell(3).setCellValue("Alpha");
            invalidQuestion.createCell(4).setCellValue("Beta");
            invalidQuestion.createCell(5).setCellValue("Gamma");
            invalidQuestion.createCell(6).setCellValue("Delta");
            invalidQuestion.createCell(14).setCellValue("Z");
            Row fewerOptionsQuestion = workbook.getSheet("Single_MCQ").createRow(4);
            fewerOptionsQuestion.createCell(0).setCellValue("Q11");
            fewerOptionsQuestion.createCell(1).setCellValue("Three-option question");
            fewerOptionsQuestion.createCell(2).setCellValue(3);
            fewerOptionsQuestion.createCell(3).setCellValue("Alpha");
            fewerOptionsQuestion.createCell(4).setCellValue("Beta");
            fewerOptionsQuestion.createCell(5).setCellValue("Gamma");
            fewerOptionsQuestion.createCell(14).setCellValue("B");
            createMcqSheet(workbook, "Multiple_MCQ", "Correct_Options", "Q2", "Multiple question", "A, C", true);
            createStatementSheet(workbook, "Yes_No", "YES_NO", "Q3");
            createMatchingSheet(workbook);
            createStatementSheet(workbook, "True_False", "TRUE_FALSE", "Q5");
            createDropdownSheet(workbook);
            createSentenceSheet(workbook);
            createImageSheet(workbook);
            XSSFSheet review = workbook.createSheet("Review_Required");
            setRow(review, 0, "Question_ID", "Review_Reason");
            setRow(review, 1, "Q9", "Check answer source");

            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            workbook.write(bytes);
            workbook.close();

            result = new ExcelQuestionImportService().importWorkbook(
                    new ByteArrayInputStream(bytes.toByteArray()),
                    servletContext(storageRoot.toString(), storageRoot.resolve("web").toString()));
            check(result.getTotalQuestionsDetected() == 11,
                    "The importer must count grouped questions and review questions once each.");
            check(result.getQuestions().size() == 9,
                    "The importer must create one model per question group and skip review questions: "
                            + result.getQuestions().size() + " imported models, "
                            + result.getFailedQuestions() + " failures.");
            check(result.getSkippedQuestions() == 1 && result.getManualReviewQuestions() == 1,
                    "Review_Required records must be reported as skipped manual-review questions.");
            check(result.getFailedQuestions() == 1
                            && result.getDetails().get(1).getReason().contains("missing option Z"),
                    "Invalid correct-answer references must be reported and rejected.");

            TestQuestion multiple = findQuestion(result.getQuestions(), "MULTI_MCQ");
            TestQuestion fewerOptions = findQuestionByText(result.getQuestions(), "Three-option question");
            check(fewerOptions.getQuestionDataJson().contains("Gamma")
                            && !fewerOptions.getQuestionDataJson().contains("Delta"),
                    "Single-answer MCQs must import their supplied options without inventing additional choices.");
            check(multiple.getAnswerKeyJson().contains("\"A\"")
                            && multiple.getAnswerKeyJson().contains("\"C\""),
                    "All correct multiple-choice answers must be preserved.");
            TestQuestion statements = findQuestion(result.getQuestions(), "YES_NO");
            check(statements.getQuestionDataJson().contains("\"id\":\"S1\"")
                            && statements.getQuestionDataJson().contains("\"id\":\"S2\""),
                    "Statements sharing a Question_ID must be grouped into a single question.");
            TestQuestion matching = findQuestion(result.getQuestions(), "MATCH");
            check(matching.getQuestionDataJson().contains("\"id\":\"L_P1\"")
                            && matching.getQuestionDataJson().contains("\"id\":\"L_P2\""),
                    "Matching pairs sharing a Question_ID must be grouped into a single question.");
            TestQuestion image = findQuestion(result.getQuestions(), "IMAGE_BASED");
            check(image.getQuestionDataJson().contains("\"sourceImageFileName\":\"image.png\""),
                    "Embedded images must be stored as managed assets and retain the source filename.");
            check(result.getDetails().get(0).getReason().contains("Check answer source"),
                    "Review_Required reason must be included in the report.");
        } finally {
            if (result != null) {
                TestMediaStorageService storage = new TestMediaStorageService();
                for (List<com.onlineinternshipin.model.StoredTestMedia> media : result.getMediaByQuestion()) {
                    for (com.onlineinternshipin.model.StoredTestMedia item : media) {
                        storage.deleteUncommitted(item);
                    }
                }
            }
            Files.deleteIfExists(storageRoot);
        }
    }

    private static void testScoreReportPdfIncludesAttemptAndResult() throws Exception {
        TestAttempt attempt = new TestAttempt();
        attempt.setAttemptId(12345);
        attempt.setTestSeriesId(7);
        attempt.setStudentName("Asha Student");
        attempt.setStudentBranch("Computer Science");
        attempt.setCollegeName("Example Engineering College");
        attempt.setTestSeriesTitle("Java Certification");
        attempt.setTestSeriesShortName("JAVA");
        attempt.setAttemptNumber(2);
        attempt.setSeriesAttemptCount(4);
        attempt.setSubmittedAt(java.sql.Timestamp.valueOf("2026-02-14 10:30:00"));
        attempt.setResultStatus("PASS");
        attempt.setPercentage(new BigDecimal("85.00"));
        attempt.setPassingPercentage(new BigDecimal("60"));
        attempt.setQuestionsAttempted(3);
        attempt.setTotalQuestions(5);
        attempt.setCorrectAnswers(2);
        attempt.setIncorrectAnswers(1);
        attempt.setTotalMarks(new BigDecimal("8.50"));
        attempt.setMaxMarks(new BigDecimal("10.00"));

        ServletContext reportContext = servletContext("", "");
        byte[] report = new TestScoreReportPdfService().generate(attempt, reportContext);
        try (PDDocument document = PDDocument.load(report)) {
            String text = new PDFTextStripper().getText(document);
            check(document.getNumberOfPages() == 1,
                    "The individual report should fit cleanly on one page.");
            check(text.contains("TEST ID: 12345") && text.contains("TEST SERIES ID: 7"),
                    "The score report must identify both this attempt and its test series.");
            check(text.contains("Asha Student") && text.contains("Computer Science")
                            && text.contains("Example Engineering College")
                            && text.contains("Java Certification")
                            && text.contains("Attempt 2 of 4"),
                    "The score report must clearly identify the student and specific test attempt.");
            check(text.contains("85.00%") && text.contains("PASS")
                            && text.contains("3 / 5") && text.contains("2")
                            && text.contains("1") && text.contains("8.50 / 10.00")
                            && text.contains("STATUS")
                            && !text.contains("Answer Review") && !text.contains("What is Java?"),
                    "The score report must show requested result details without answer review.");
            check(containsPdfImage(document),
                    "The individual report must embed the KasNet company header artwork.");
        }

        attempt.setResultStatus("FAIL");
        byte[] failedReport = new TestScoreReportPdfService().generate(attempt, reportContext);
        try (PDDocument document = PDDocument.load(failedReport)) {
            String text = new PDFTextStripper().getText(document);
            check(text.contains("FAIL"),
                    "A failed attempt must display a clear FAIL status in the report.");
        }
    }

    private static void testHistoryReportPdfIncludesAllAttemptsAcrossPages() throws Exception {
        User profile = new User();
        profile.setFirstName("Asha");
        profile.setLastName("Student");
        profile.setBranch("Computer Science");
        profile.setCollegeName("Example Engineering College");

        List<TestAttempt> attempts = new ArrayList<>();
        for (int i = 1; i <= 18; i++) {
            TestAttempt attempt = new TestAttempt();
            attempt.setAttemptId(2000 + i);
            attempt.setTestSeriesId(i == 18 ? 8 : 7);
            attempt.setTestSeriesTitle(i == 18
                    ? "Final Platform Foundations" : "Java Certification");
            attempt.setTestSeriesShortName(i == 18 ? "PLAT" : "JAVA");
            attempt.setAttemptNumber(i == 18 ? 1 : i);
            attempt.setSeriesAttemptCount(i == 18 ? 1 : 17);
            attempt.setSubmittedAt(java.sql.Timestamp.valueOf("2026-03-01 09:00:00"));
            attempt.setPercentage(new BigDecimal(i % 2 == 0 ? "82.50" : "45.00"));
            attempt.setResultStatus(i % 2 == 0 ? "PASS" : "FAIL");
            attempt.setTotalMarks(new BigDecimal("8.50"));
            attempt.setMaxMarks(new BigDecimal("10.00"));
            attempts.add(attempt);
        }

        byte[] report = new TestAttemptHistoryPdfService().generate(profile, attempts,
                servletContext("", ""));
        try (PDDocument document = PDDocument.load(report)) {
            String text = new PDFTextStripper().getText(document);
            check(document.getNumberOfPages() > 1,
                    "The all-time history report must paginate longer attempt histories.");
            check(text.contains("Asha Student") && text.contains("Computer Science")
                            && text.contains("Example Engineering College"),
                    "The all-time report must include the student's profile details.");
            check(text.contains("Completed Attempts") && text.contains("Passed")
                            && text.contains("Failed") && text.contains("82.50%")
                            && text.contains("45.00%") && text.contains("8.50 / 10.00"),
                    "The all-time report must summarize attempts and include result percentages and marks.");
            check(text.contains("Test ID") && text.contains("Attempt")
                            && text.contains("2018") && text.contains("Final Platform Foundations")
                            && text.contains("TEST SERIES: JAVA - Java Certification")
                            && text.contains("TEST SERIES: PLAT - Final Platform Foundations")
                            && text.contains("17 ATTEMPTS") && text.contains("1 ATTEMPT")
                            && !text.contains("Answer Review"),
                    "The report must group attempts into a separate table per attempted test series.");
            check(containsPdfImage(document),
                    "The all-time report must embed the KasNet company header artwork.");
        }
    }

    private static boolean containsPdfImage(PDDocument document) throws IOException {
        for (org.apache.pdfbox.pdmodel.PDPage page : document.getPages()) {
            for (COSName name : page.getResources().getXObjectNames()) {
                if (page.getResources().getXObject(name) instanceof PDImageXObject) {
                    return true;
                }
            }
        }
        return false;
    }

    private static TestQuestion findQuestionByText(List<TestQuestion> questions, String text) {
        for (TestQuestion question : questions) {
            if (text.equals(question.getQuestionText())) {
                return question;
            }
        }
        throw new AssertionError("Expected question not found: " + text);
    }

    private static void createMcqSheet(XSSFWorkbook workbook, String name, String correctHeader,
                                       String id, String question, String correct, boolean multiple) {
        XSSFSheet sheet = workbook.createSheet(name);
        String[] headers = new String[15];
        headers[0] = "Question_ID";
        headers[1] = "Question_Text";
        headers[2] = "Option_Count";
        for (int i = 0; i < 10; i++) {
            headers[i + 3] = "Option_" + (char) ('A' + i);
        }
        headers[13] = "Additional_Options";
        headers[14] = correctHeader;
        Row header = sheet.createRow(0);
        for (int i = 0; i < headers.length; i++) {
            header.createCell(i).setCellValue(headers[i]);
        }
        Row row = sheet.createRow(1);
        row.createCell(0).setCellValue(id);
        row.createCell(1).setCellValue(question);
        row.createCell(2).setCellValue(multiple ? 3 : 4);
        row.createCell(3).setCellValue("Alpha");
        row.createCell(4).setCellValue("Beta");
        row.createCell(5).setCellValue("Gamma");
        if (!multiple) {
            row.createCell(6).setCellValue("Delta");
        }
        row.createCell(14).setCellValue(correct);
    }

    private static void createStatementSheet(XSSFWorkbook workbook, String sheetName,
                                             String type, String questionId) {
        XSSFSheet sheet = workbook.createSheet(sheetName);
        String first = "YES_NO".equals(type) ? "YES" : "TRUE";
        String second = "YES_NO".equals(type) ? "NO" : "FALSE";
        setRow(sheet, 0, "Question_ID", "Parent_Question", "Statement_ID",
                "Statement_Text", "Correct_Answer");
        setRow(sheet, 1, questionId, "Answer each statement", "S1", "First statement", first);
        setRow(sheet, 2, questionId, "Answer each statement", "S2", "Second statement", second);
    }

    private static void createMatchingSheet(XSSFWorkbook workbook) {
        XSSFSheet sheet = workbook.createSheet("Matching");
        setRow(sheet, 0, "Question_ID", "Question_Text", "Pair_ID", "Left_Item", "Right_Item");
        setRow(sheet, 1, "Q4", "Match the pairs", "P1", "Left one", "Right one");
        setRow(sheet, 2, "Q4", "Match the pairs", "P2", "Left two", "Right two");
    }

    private static void createDropdownSheet(XSSFWorkbook workbook) {
        XSSFSheet sheet = workbook.createSheet("Dropdown_Blanks");
        String[] headers = {"Question_ID", "Parent_Question", "Blank_ID", "Blank_Text", "Choice_Count",
                "Choice_A", "Choice_B", "Choice_C", "Choice_D", "Choice_E", "Choice_F", "Choice_G",
                "Choice_H", "Choice_I", "Choice_J", "Additional_Choices", "Correct_Choice"};
        setRow(sheet, 0, headers);
        setRow(sheet, 1, "Q6", "Complete the sentence", "B1", "First blank", "2",
                "One", "Two", "", "", "", "", "", "", "", "", "", "A");
        setRow(sheet, 2, "Q6", "Complete the sentence", "B2", "Second blank", "2",
                "Three", "Four", "", "", "", "", "", "", "", "", "", "B");
    }

    private static void createSentenceSheet(XSSFWorkbook workbook) {
        XSSFSheet sheet = workbook.createSheet("Sentence_Completion");
        setRow(sheet, 0, "Question_ID", "Parent_Question", "Blank_ID", "Blank_Text",
                "Correct_Answer", "Alternative_Answers", "Case_Sensitive");
        setRow(sheet, 1, "Q7", "Complete the statements", "B1", "First blank", "Azure",
                "Microsoft Azure|MS Azure", "false");
        setRow(sheet, 2, "Q7", "Complete the statements", "B2", "Second blank", "Portal",
                "", "false");
    }

    private static void createImageSheet(XSSFWorkbook workbook) throws IOException {
        XSSFSheet sheet = workbook.createSheet("Image_Questions");
        String[] headers = new String[17];
        headers[0] = "Question_ID";
        headers[1] = "Question_Text";
        headers[2] = "Image_File_Name";
        headers[3] = "Response_Type";
        headers[4] = "Option_Count";
        for (int i = 0; i < 10; i++) {
            headers[i + 5] = "Option_" + (char) ('A' + i);
        }
        headers[15] = "Additional_Options";
        headers[16] = "Correct_Answer";
        setRow(sheet, 0, headers);
        setRow(sheet, 1, "Q8", "Identify the image", "image.png", "SINGLE_MCQ", "4",
                "Alpha", "Beta", "Gamma", "Delta", "", "", "", "", "", "", "");
        Row answerRow = sheet.getRow(1);
        answerRow.createCell(16).setCellValue("B");

        BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream imageBytes = new ByteArrayOutputStream();
        ImageIO.write(image, "png", imageBytes);
        int pictureIndex = workbook.addPicture(imageBytes.toByteArray(), Workbook.PICTURE_TYPE_PNG);
        XSSFDrawing drawing = sheet.createDrawingPatriarch();
        ClientAnchor anchor = workbook.getCreationHelper().createClientAnchor();
        anchor.setCol1(0);
        anchor.setCol2(1);
        anchor.setRow1(1);
        anchor.setRow2(2);
        drawing.createPicture(anchor, pictureIndex);
    }

    private static void setRow(XSSFSheet sheet, int rowIndex, String... values) {
        Row row = sheet.createRow(rowIndex);
        for (int i = 0; i < values.length; i++) {
            row.createCell(i).setCellValue(values[i]);
        }
    }

    private static TestQuestion findQuestion(java.util.List<TestQuestion> questions, String type) {
        for (TestQuestion question : questions) {
            if (type.equals(question.getQuestionType())) {
                return question;
            }
        }
        throw new AssertionError("Imported question type not found: " + type);
    }

    private static void testSeriesQuestionCountDefaultsToFortyAndCanBeChanged() {
        TestSeries series = new TestSeries();
        check(series.getQuestionsPerExam() == 40, "New test series must default to 40 questions.");
        check(series.getDurationSeconds() == 2400,
                "The default exam duration must be one minute per question.");
        series.setPublished(true);
        series.setQuestionCount(39);
        check(!series.isReadyForExam() && series.getQuestionsNeeded() == 1,
                "Readiness must use the configured question count.");

        series.setQuestionsPerExam(30);
        check(series.isReadyForExam() && series.getQuestionsNeeded() == 0,
                "An edited question count must control exam readiness.");
        check(series.getDurationSeconds() == 1800,
                "The configured question count must determine the exam duration.");
    }

    private static void testQuestionFormBuilderSupportsAllManualTypes() {
        Map<String, String[]> parameters = new HashMap<>();
        parameters.put("optionId", new String[]{"A", "B", "C", "D"});
        parameters.put("optionText", new String[]{"One", "Two", "Three", "Four"});
        parameters.put("correctOptionId", new String[]{"C"});
        assertBuilt("SINGLE_MCQ", parameters, 0);

        parameters.put("optionId", new String[]{"A", "B", "C", "D", "E"});
        parameters.put("optionText", new String[]{"One", "Two", "Three", "Four", ""});
        TestQuestionFormBuilder.BuiltQuestion withoutFifth =
                TestQuestionFormBuilder.build("SINGLE_MCQ", parameters);
        assertValid("SINGLE_MCQ", withoutFifth.getQuestionDataJson(),
                withoutFifth.getAnswerKeyJson(), 0);
        check(!withoutFifth.getQuestionDataJson().contains("\"id\":\"E\""),
                "The empty optional fifth option was not omitted.");

        parameters.put("correctOptionId", new String[]{"E"});
        try {
            TestQuestionFormBuilder.build("SINGLE_MCQ", parameters);
            throw new AssertionError("An empty optional fifth option was selectable as the answer.");
        } catch (IllegalArgumentException expected) {
            check(expected.getMessage().contains("optional fifth option"),
                    "Unexpected error for selecting an empty fifth option.");
        }

        parameters.put("optionText", new String[]{"One", "Two", "Three", "Four", "Five"});
        assertBuilt("SINGLE_MCQ", parameters, 0);

        parameters = new HashMap<>();
        parameters.put("optionId", new String[]{"A", "B", "C"});
        parameters.put("optionText", new String[]{"One", "Two", "Three"});
        parameters.put("correctOptionId", new String[]{"A", "C"});
        assertBuilt("MULTI_MCQ", parameters, 0);

        parameters = new HashMap<>();
        parameters.put("statementId", new String[]{"S1", "S2"});
        parameters.put("statementText", new String[]{"First statement", "Second statement"});
        parameters.put("statementAnswer", new String[]{"YES", "NO"});
        assertBuilt("YES_NO", parameters, 0);
        parameters.put("statementAnswer", new String[]{"TRUE", "FALSE"});
        assertBuilt("TRUE_FALSE", parameters, 0);

        parameters = new HashMap<>();
        parameters.put("leftId", new String[]{"L1", "L2"});
        parameters.put("leftText", new String[]{"Left one", "Left two"});
        parameters.put("rightId", new String[]{"R1", "R2"});
        parameters.put("rightText", new String[]{"Right one", "Right two"});
        parameters.put("match_L1", new String[]{"R1"});
        parameters.put("match_L2", new String[]{"R2"});
        assertBuilt("MATCH", parameters, 0);

        parameters = new HashMap<>();
        parameters.put("blankId", new String[]{"B1"});
        parameters.put("blankPrompt", new String[]{"Choose"});
        parameters.put("choiceId_B1", new String[]{"C1", "C2"});
        parameters.put("choiceText_B1", new String[]{"First", "Second"});
        parameters.put("dropdownCorrect_B1", new String[]{"C2"});
        assertBuilt("DROPDOWN", parameters, 0);

        parameters = new HashMap<>();
        parameters.put("sentenceBlankId", new String[]{"B1"});
        parameters.put("sentenceBlankPrompt", new String[]{"Complete"});
        parameters.put("acceptedAnswer_B1", new String[]{"Azure", "Microsoft Azure"});
        parameters.put("caseSensitive", new String[]{"false"});
        parameters.put("ignorePunctuation", new String[]{"false"});
        parameters.put("normalizeWhitespace", new String[]{"true"});
        assertBuilt("SENTENCE_COMPLETION", parameters, 0);
        parameters.put("caseSensitive", new String[]{"sometimes"});
        try {
            TestQuestionFormBuilder.build("SENTENCE_COMPLETION", parameters);
            throw new AssertionError("Invalid sentence-completion grading options were accepted.");
        } catch (IllegalArgumentException expected) {
            check(expected.getMessage().contains("caseSensitive"),
                    "Unexpected error for invalid sentence grading options.");
        }

        parameters.put("caseSensitive", new String[]{"false"});
        parameters.put("imageResponseType", new String[]{"SENTENCE_COMPLETION"});
        TestQuestionFormBuilder.BuiltQuestion imageBuilt =
                TestQuestionFormBuilder.build("IMAGE_BASED", parameters);
        assertValid("IMAGE_BASED", imageBuilt.getQuestionDataJson(),
                imageBuilt.getAnswerKeyJson(), 1);
        check(!imageBuilt.getQuestionDataJson().contains("acceptedAnswers"),
                "The image builder placed accepted answers in display data.");
    }

    private static void testEightQuestionTypesAndPartialCredit() {
        String mcqData = "{\"options\":["
                + "{\"id\":\"A\",\"text\":\"One\"},{\"id\":\"B\",\"text\":\"Two\"},"
                + "{\"id\":\"C\",\"text\":\"Three\"},{\"id\":\"D\",\"text\":\"Four\"},"
                + "{\"id\":\"E\",\"text\":\"Five\"}]}";
        assertValid("SINGLE_MCQ", mcqData, "{\"correctOptionIds\":[\"B\"]}", 0);
        String fourOptionMcqData = "{\"options\":["
                + "{\"id\":\"A\",\"text\":\"One\"},{\"id\":\"B\",\"text\":\"Two\"},"
                + "{\"id\":\"C\",\"text\":\"Three\"},{\"id\":\"D\",\"text\":\"Four\"}]}";
        assertValid("SINGLE_MCQ", fourOptionMcqData, "{\"correctOptionIds\":[\"B\"]}", 0);
        assertValid("SINGLE_MCQ", "{\"options\":[{\"id\":\"A\",\"text\":\"One\"},"
                        + "{\"id\":\"B\",\"text\":\"Two\"},{\"id\":\"C\",\"text\":\"Three\"}]}",
                "{\"correctOptionIds\":[\"B\"]}", 0);
        check(!TestQuestionData.validate("SINGLE_MCQ",
                        "{\"options\":[{\"id\":\"A\",\"text\":\"One\"}]}",
                        "{\"correctOptionIds\":[\"A\"]}", 0).isEmpty(),
                "Single-answer MCQ validation accepted fewer than two options.");
        assertGrade("SINGLE_MCQ", mcqData, "{\"correctOptionIds\":[\"B\"]}",
                "{\"selectedOptionIds\":[\"B\"]}", "1");

        String multiData = "{\"options\":[{\"id\":\"A\",\"text\":\"One\"},"
                + "{\"id\":\"B\",\"text\":\"Two\"},{\"id\":\"C\",\"text\":\"Three\"}]}";
        assertValid("MULTI_MCQ", multiData, "{\"correctOptionIds\":[\"A\",\"C\"]}", 0);
        assertGrade("MULTI_MCQ", multiData, "{\"correctOptionIds\":[\"A\",\"C\"]}",
                "{\"selectedOptionIds\":[\"C\",\"A\"]}", "1");

        String yesNoData = "{\"statements\":[{\"id\":\"S1\",\"text\":\"First\"},"
                + "{\"id\":\"S2\",\"text\":\"Second\"}]}";
        String yesNoKey = "{\"answers\":{\"S1\":\"YES\",\"S2\":\"NO\"}}";
        assertValid("YES_NO", yesNoData, yesNoKey, 0);
        assertValidResponse("YES_NO", yesNoData, "{\"answers\":{\"S1\":\"YES\"}}");
        assertGrade("YES_NO", yesNoData, yesNoKey,
                "{\"answers\":{\"S1\":\"YES\",\"S2\":\"YES\"}}", "0.5");

        String trueFalseData = "{\"statements\":[{\"id\":\"T1\",\"text\":\"First\"},"
                + "{\"id\":\"T2\",\"text\":\"Second\"}]}";
        String trueFalseKey = "{\"answers\":{\"T1\":\"TRUE\",\"T2\":\"FALSE\"}}";
        assertValid("TRUE_FALSE", trueFalseData, trueFalseKey, 0);
        assertGrade("TRUE_FALSE", trueFalseData, trueFalseKey,
                "{\"answers\":{\"T1\":\"TRUE\"}}", "0.5");

        String matchData = "{\"leftItems\":[{\"id\":\"L1\",\"text\":\"One\"},"
                + "{\"id\":\"L2\",\"text\":\"Two\"}],\"rightItems\":["
                + "{\"id\":\"R1\",\"text\":\"First\"},{\"id\":\"R2\",\"text\":\"Second\"}]}";
        String matchKey = "{\"matches\":{\"L1\":\"R1\",\"L2\":\"R2\"}}";
        assertValid("MATCH", matchData, matchKey, 0);
        assertGrade("MATCH", matchData, matchKey, "{\"matches\":{\"L1\":\"R1\"}}", "0.5");

        String dropdownData = "{\"blanks\":[{\"id\":\"B1\",\"prompt\":\"First\","
                + "\"choices\":[{\"id\":\"A\",\"text\":\"One\"},{\"id\":\"B\",\"text\":\"Two\"}]},"
                + "{\"id\":\"B2\",\"prompt\":\"Second\","
                + "\"choices\":[{\"id\":\"C\",\"text\":\"Three\"},{\"id\":\"D\",\"text\":\"Four\"}]}]}";
        String dropdownKey = "{\"selections\":{\"B1\":\"A\",\"B2\":\"D\"}}";
        assertValid("DROPDOWN", dropdownData, dropdownKey, 0);
        assertGrade("DROPDOWN", dropdownData, dropdownKey,
                "{\"selections\":{\"B1\":\"A\"}}", "0.5");

        String sentenceData = "{\"blanks\":[{\"id\":\"B1\",\"prompt\":\"First\"},"
                + "{\"id\":\"B2\",\"prompt\":\"Second\"}],\"caseSensitive\":false,"
                + "\"normalizeWhitespace\":true,\"ignorePunctuation\":false}";
        String sentenceKey = "{\"acceptedAnswers\":{\"B1\":[\"Azure\",\"Microsoft Azure\"],"
                + "\"B2\":[\"Portal\"]}}";
        assertValid("SENTENCE_COMPLETION", sentenceData, sentenceKey, 0);
        assertValidResponse("SENTENCE_COMPLETION", sentenceData,
                "{\"answers\":{\"B1\":\"azure\"}}");
        assertGrade("SENTENCE_COMPLETION", sentenceData, sentenceKey,
                "{\"answers\":{\"B1\":\"azure\",\"B2\":\"wrong\"}}", "0.5");
        check(TestQuestionData.formatAnswer("SENTENCE_COMPLETION", sentenceData, sentenceKey)
                        .contains("Azure"),
                "Sentence completion answer review did not show an accepted answer.");

        String imageData = "{\"responseType\":\"SINGLE_MCQ\",\"options\":["
                + "{\"id\":\"A\",\"text\":\"One\"},{\"id\":\"B\",\"text\":\"Two\"},"
                + "{\"id\":\"C\",\"text\":\"Three\"},{\"id\":\"D\",\"text\":\"Four\"},"
                + "{\"id\":\"E\",\"text\":\"Five\"}]}";
        assertValid("IMAGE_BASED", imageData, "{\"correctOptionIds\":[\"A\"]}", 1);
        assertGrade("IMAGE_BASED", imageData, "{\"correctOptionIds\":[\"A\"]}",
                "{\"selectedOptionIds\":[\"A\"]}", "1");
    }

    private static void testAnswerReviewUsesHumanReadableLabels() {
        String mcqData = "{\"options\":["
                + "{\"id\":\"opt-a91\",\"text\":\"Alpha\"},"
                + "{\"id\":\"opt-b82\",\"text\":\"Beta\"},"
                + "{\"id\":\"opt-c73\",\"text\":\"Gamma\"},"
                + "{\"id\":\"opt-d64\",\"text\":\"Delta\"},"
                + "{\"id\":\"opt-e55\",\"text\":\"Epsilon\"}]}";
        String singleAnswer = TestQuestionData.formatAnswer("SINGLE_MCQ", mcqData,
                "{\"correctOptionIds\":[\"opt-e55\"]}");
        check("E. Epsilon".equals(singleAnswer),
                "Single-answer review exposed an internal option id instead of its letter and text.");
        String multipleAnswer = TestQuestionData.formatAnswer("MULTI_MCQ", mcqData,
                "{\"selectedOptionIds\":[\"opt-b82\",\"opt-e55\"]}");
        check("B. Beta, E. Epsilon".equals(multipleAnswer),
                "Multiple-answer review did not use the visible option labels.");
        List<String> multipleAnswerItems = TestQuestionData.formatAnswerItems("MULTI_MCQ",
                mcqData, "{\"selectedOptionIds\":[\"opt-b82\",\"opt-e55\"]}");
        check(multipleAnswerItems.size() == 2
                        && "B. Beta".equals(multipleAnswerItems.get(0))
                        && "E. Epsilon".equals(multipleAnswerItems.get(1)),
                "Multiple-choice answer review must put each selected option on its own row.");

        String imageData = "{\"responseType\":\"SINGLE_MCQ\",\"options\":["
                + "{\"id\":\"image-opt-a\",\"text\":\"First\"},"
                + "{\"id\":\"image-opt-b\",\"text\":\"Second\"}]}";
        check("B. Second".equals(TestQuestionData.formatAnswer("IMAGE_BASED", imageData,
                        "{\"correctOptionIds\":[\"image-opt-b\"]}")),
                "Image-based MCQ review did not use the visible option label.");

        String yesNoData = "{\"statements\":[{\"id\":\"statement-yes-1\","
                + "\"text\":\"Protect the data\"}]}";
        check("Protect the data: Yes".equals(TestQuestionData.formatAnswer("YES_NO", yesNoData,
                        "{\"answers\":{\"statement-yes-1\":\"YES\"}}")),
                "Yes/No review did not display the statement and readable choice.");
        String multipleYesNoData = "{\"statements\":[{\"id\":\"statement-yes-1\","
                + "\"text\":\"Protect the data\"},{\"id\":\"statement-no-2\","
                + "\"text\":\"Share the password\"}]}";
        List<String> yesNoItems = TestQuestionData.formatAnswerItems("YES_NO",
                multipleYesNoData,
                "{\"answers\":{\"statement-yes-1\":\"YES\",\"statement-no-2\":\"NO\"}}");
        check(yesNoItems.size() == 2
                        && "Protect the data: Yes".equals(yesNoItems.get(0))
                        && "Share the password: No".equals(yesNoItems.get(1)),
                "Multiple Yes/No answers must each be displayed on their own row.");
        List<String> partialYesNoItems = TestQuestionData.formatAnswerItems("YES_NO",
                multipleYesNoData, "{\"answers\":{\"statement-yes-1\":\"YES\"}}");
        check(partialYesNoItems.size() == 2
                        && "Share the password: Not answered".equals(partialYesNoItems.get(1)),
                "Unanswered statements must remain visible as separate answer rows.");

        String trueFalseData = "{\"statements\":[{\"id\":\"statement-tf-1\","
                + "\"text\":\"The service analyzes video\"}]}";
        check("The service analyzes video: False".equals(
                        TestQuestionData.formatAnswer("TRUE_FALSE", trueFalseData,
                                "{\"answers\":{\"statement-tf-1\":\"FALSE\"}}")),
                "True/False review did not display the statement and readable choice.");

        String matchData = "{\"leftItems\":[{\"id\":\"left-unique-1\",\"text\":\"Azure\"}],"
                + "\"rightItems\":[{\"id\":\"right-unique-1\",\"text\":\"Cloud platform\"}]}";
        check("Azure -> Cloud platform".equals(TestQuestionData.formatAnswer("MATCH", matchData,
                        "{\"matches\":{\"left-unique-1\":\"right-unique-1\"}}")),
                "Matching review exposed internal item ids.");
        String multipleMatchData = "{\"leftItems\":[{\"id\":\"left-unique-1\",\"text\":\"Azure\"},"
                + "{\"id\":\"left-unique-2\",\"text\":\"Java\"}],\"rightItems\":["
                + "{\"id\":\"right-unique-1\",\"text\":\"Cloud platform\"},"
                + "{\"id\":\"right-unique-2\",\"text\":\"Programming language\"}]}";
        List<String> matchingItems = TestQuestionData.formatAnswerItems("MATCH",
                multipleMatchData,
                "{\"matches\":{\"left-unique-1\":\"right-unique-1\","
                        + "\"left-unique-2\":\"right-unique-2\"}}");
        check(matchingItems.size() == 2
                        && "Azure -> Cloud platform".equals(matchingItems.get(0))
                        && "Java -> Programming language".equals(matchingItems.get(1)),
                "Multiple matching pairs must each be displayed on their own row.");
        List<String> partialMatchingItems = TestQuestionData.formatAnswerItems("MATCH",
                multipleMatchData, "{\"matches\":{\"left-unique-1\":\"right-unique-1\"}}");
        check(partialMatchingItems.size() == 2
                        && "Java -> Not answered".equals(partialMatchingItems.get(1)),
                "Unmatched items must remain visible as separate answer rows.");

        String dropdownData = "{\"blanks\":[{\"id\":\"blank-unique-1\",\"prompt\":\"Service\","
                + "\"choices\":[{\"id\":\"choice-unique-1\",\"text\":\"Vision\"}]}]}";
        check("Service: Vision".equals(TestQuestionData.formatAnswer("DROPDOWN", dropdownData,
                        "{\"selections\":{\"blank-unique-1\":\"choice-unique-1\"}}")),
                "Dropdown review exposed internal choice ids.");

        String sentenceData = "{\"blanks\":[{\"id\":\"blank-sentence-1\","
                + "\"prompt\":\"Complete the phrase\"}]}";
        check("Complete the phrase: Azure".equals(
                        TestQuestionData.formatAnswer("SENTENCE_COMPLETION", sentenceData,
                                "{\"acceptedAnswers\":{\"blank-sentence-1\":[\"Azure\"]}}")),
                "Sentence-completion review exposed an internal blank id.");
    }

    private static void testStudentPayloadDoesNotExposeGradingFields() {
        String studentData = TestQuestionData.forStudent(
                "{\"options\":[{\"id\":\"A\",\"text\":\"One\"}],"
                        + "\"correctOptionIds\":[\"A\"],\"answers\":{\"S1\":\"YES\"},"
                        + "\"acceptedAnswers\":{\"B1\":[\"secret\"]},"
                        + "\"explanation\":\"Hidden until review\",\"_pointsSnapshot\":\"1\"}");
        check(!studentData.contains("correctOptionIds"), "Student data leaked correct option ids.");
        check(!studentData.contains("\"answers\""), "Student data leaked statement answer data.");
        check(!studentData.contains("acceptedAnswers"), "Student data leaked accepted answers.");
        check(!studentData.contains("explanation"), "Student data leaked the explanation.");
        check(!studentData.contains("_pointsSnapshot"), "Student data leaked its marks snapshot.");
    }

    private static void testMediaStorageStaysOutsideWebRoot() throws Exception {
        TestMediaStorageService storage = new TestMediaStorageService();
        Path webRoot = Paths.get(System.getProperty("java.io.tmpdir"),
                "online-internship-test-webroot").toAbsolutePath().normalize();
        Path safeStorageRoot = webRoot.resolveSibling("online-internship-media");
        ServletContext outsideContext = servletContext(safeStorageRoot.toString(), webRoot.toString());
        Path storedPath = storage.resolveStoredPath(outsideContext,
                "uploads/test-series/0123456789abcdef0123456789abcdef.png");
        check(!storedPath.startsWith(webRoot), "Question media resolved inside the public web root.");

        ServletContext insideContext = servletContext(
                webRoot.resolve("uploads/test-series").toString(), webRoot.toString());
        try {
            storage.resolveStoredPath(insideContext,
                    "uploads/test-series/0123456789abcdef0123456789abcdef.png");
            throw new AssertionError("A public-web-root media directory was accepted.");
        } catch (IOException expected) {
            check(expected.getMessage().contains("outside the public web root"),
                    "Unexpected error for an unsafe media root: " + expected.getMessage());
        }
    }

    private static ServletContext servletContext(final String storageRoot, final String webRoot) {
        return (ServletContext) Proxy.newProxyInstance(
                ServletContext.class.getClassLoader(),
                new Class<?>[]{ServletContext.class},
                (proxy, method, args) -> {
                    if ("getInitParameter".equals(method.getName())) {
                        return "testMediaStorageRoot".equals(args[0]) ? storageRoot : null;
                    }
                    if ("getRealPath".equals(method.getName()) && "/".equals(args[0])) {
                        return webRoot;
                    }
                    if ("getResourceAsStream".equals(method.getName())
                            && "/WEB-INF/company-header.jpg".equals(args[0])) {
                        return findCompanyHeader();
                    }
                    return null;
                });
    }

    private static InputStream findCompanyHeader() throws IOException {
        Path current = Paths.get("").toAbsolutePath().normalize();
        while (current != null) {
            Path direct = current.resolve("WebContent").resolve("WEB-INF")
                    .resolve("company-header.jpg");
            if (Files.isRegularFile(direct)) {
                return Files.newInputStream(direct);
            }
            Path nested = current.resolve("Kasanet_Online_Internship")
                    .resolve("WebContent").resolve("WEB-INF").resolve("company-header.jpg");
            if (Files.isRegularFile(nested)) {
                return Files.newInputStream(nested);
            }
            current = current.getParent();
        }
        return null;
    }

    private static void assertValid(String type, String data, String key, int mediaCount) {
        List<String> errors = TestQuestionData.validate(type, data, key, mediaCount);
        check(errors.isEmpty(), type + " question was invalid: " + errors);
    }

    private static void assertBuilt(String type, Map<String, String[]> parameters, int mediaCount) {
        TestQuestionFormBuilder.BuiltQuestion built = TestQuestionFormBuilder.build(type, parameters);
        assertValid(type, built.getQuestionDataJson(), built.getAnswerKeyJson(), mediaCount);
        check(!built.getQuestionDataJson().contains("correctOptionIds")
                        && !built.getQuestionDataJson().contains("\"answers\"")
                        && !built.getQuestionDataJson().contains("acceptedAnswers"),
                type + " builder put grading data in the question display payload.");
    }

    private static void assertValidResponse(String type, String data, String response) {
        List<String> errors = TestQuestionData.validateResponse(type, data, response);
        check(errors.isEmpty(), type + " response was invalid: " + errors);
    }

    private static void assertGrade(String type, String data, String key,
                                   String response, String expected) {
        BigDecimal score = TestQuestionData.scoreFraction(type, data, key, response);
        check(score.compareTo(new BigDecimal(expected)) == 0,
                type + " score was " + score + " instead of " + expected);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
