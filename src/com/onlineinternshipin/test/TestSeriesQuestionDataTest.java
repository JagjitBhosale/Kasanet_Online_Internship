package com.onlineinternshipin.test;

import com.onlineinternshipin.model.TestSeries;
import com.onlineinternshipin.service.TestMediaStorageService;
import com.onlineinternshipin.utility.TestQuestionData;
import com.onlineinternshipin.utility.TestQuestionFormBuilder;

import javax.servlet.ServletContext;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
        System.out.println("TestSeriesQuestionDataTest: all checks passed.");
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
        check(!TestQuestionData.validate("SINGLE_MCQ",
                        "{\"options\":[{\"id\":\"A\",\"text\":\"One\"},"
                                + "{\"id\":\"B\",\"text\":\"Two\"},"
                                + "{\"id\":\"C\",\"text\":\"Three\"}]}",
                        "{\"correctOptionIds\":[\"B\"]}", 0).isEmpty(),
                "Single-answer MCQ validation accepted fewer than four options.");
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
                    return null;
                });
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
