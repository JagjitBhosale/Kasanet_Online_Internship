package com.onlineinternshipin.service;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.Gson;
import com.onlineinternshipin.model.StoredTestMedia;
import com.onlineinternshipin.model.TestQuestion;
import com.onlineinternshipin.model.TestQuestionType;
import com.onlineinternshipin.utility.TestQuestionData;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFPicture;
import org.apache.poi.xssf.usermodel.XSSFPictureData;
import org.apache.poi.xssf.usermodel.XSSFShape;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import javax.servlet.ServletContext;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public class ExcelQuestionImportService {
    public static final long MAX_WORKBOOK_BYTES = 10 * 1024 * 1024L;

    private static final Gson GSON = new Gson();
    private static final Pattern LIST_SEPARATOR = Pattern.compile("\\s*(?:[,;|]\\s*|\\r?\\n)+\\s*");
    private static final List<String> OPTION_COLUMNS = Arrays.asList(
            "Option_A", "Option_B", "Option_C", "Option_D", "Option_E",
            "Option_F", "Option_G", "Option_H", "Option_I", "Option_J");
    private static final List<String> CHOICE_COLUMNS = Arrays.asList(
            "Choice_A", "Choice_B", "Choice_C", "Choice_D", "Choice_E",
            "Choice_F", "Choice_G", "Choice_H", "Choice_I", "Choice_J");
    private static final Map<String, SheetDefinition> SUPPORTED_SHEETS = createSheetDefinitions();

    private final TestMediaStorageService mediaStorage;

    public ExcelQuestionImportService() {
        this(new TestMediaStorageService());
    }

    ExcelQuestionImportService(TestMediaStorageService mediaStorage) {
        this.mediaStorage = mediaStorage;
    }

    public ImportResult importWorkbook(InputStream input, ServletContext context) throws IOException {
        if (input == null) {
            throw new IllegalArgumentException("Select an .xlsx workbook.");
        }
        ImportResult result = new ImportResult();
        try {
            try (XSSFWorkbook workbook = new XSSFWorkbook(input)) {
                DataFormatter formatter = new DataFormatter(Locale.ROOT);
                FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
                Set<String> seenIds = new HashSet<>();
                Set<String> reviewIds = Collections.emptySet();

                int reviewSheetIndex = workbook.getSheetIndex("Review_Required");
                if (reviewSheetIndex >= 0) {
                    reviewIds = processReviewSheet(workbook.getSheetAt(reviewSheetIndex),
                            formatter, evaluator, result);
                }

                for (int sheetIndex = 0; sheetIndex < workbook.getNumberOfSheets(); sheetIndex++) {
                    XSSFSheet sheet = workbook.getSheetAt(sheetIndex);
                    String sheetName = sheet.getSheetName();
                    if ("Review_Required".equalsIgnoreCase(sheetName)) {
                        continue;
                    }

                    SheetDefinition definition = findDefinition(sheetName);
                    if (definition == null) {
                        processUnsupportedSheet(sheet, formatter, evaluator, result);
                        continue;
                    }

                    List<ExcelRow> rows = readRows(sheet, formatter, evaluator, definition, result);
                    List<QuestionGroup> groups = groupRows(rows);
                    Map<Integer, List<EmbeddedImage>> embeddedImages =
                            "IMAGE_QUESTIONS".equalsIgnoreCase(definition.sheetName)
                                    ? readEmbeddedImages(sheet) : Collections.<Integer, List<EmbeddedImage>>emptyMap();

                    for (QuestionGroup group : groups) {
                        if (group.questionId != null && reviewIds.contains(group.questionId)) {
                            continue;
                        }
                        result.totalQuestionsDetected++;
                        if (group.questionId == null) {
                            result.addFailure("", definition.sheetName,
                                    "Question_ID is missing (Excel row " + group.rows.get(0).rowNumber + ").");
                            continue;
                        }
                        if (!seenIds.add(group.questionId)) {
                            result.addFailure(group.questionId, definition.sheetName,
                                    "Question_ID is duplicated across workbook sheets.");
                            continue;
                        }
                        if (!definition.grouped && group.rows.size() > 1) {
                            result.addFailure(group.questionId, definition.sheetName,
                                    "Question_ID is duplicated in a sheet where each question must occupy one row.");
                            continue;
                        }
                        try {
                            TestQuestion question = mapQuestion(definition, group);
                            boolean imageQuestion = "IMAGE_QUESTIONS".equalsIgnoreCase(definition.sheetName);
                            TestQuestionData.validateOrThrow(question.getQuestionType(), question.getQuestionText(),
                                    question.getQuestionDataJson(), question.getAnswerKeyJson(),
                                    imageQuestion ? 1 : 0);
                            List<StoredTestMedia> media = imageQuestion
                                    ? extractImage(group.rows.get(0), embeddedImages, context)
                                    : Collections.<StoredTestMedia>emptyList();
                            result.addQuestion(group.questionId, question, media);
                        } catch (IllegalArgumentException | IOException ex) {
                            result.addFailure(group.questionId, definition.sheetName, ex.getMessage());
                        }
                    }
                }
            }
        } catch (IOException | RuntimeException ex) {
            cleanupStagedMedia(result, ex);
            throw ex;
        }
        return result;
    }

    private List<ExcelRow> readRows(XSSFSheet sheet, DataFormatter formatter, FormulaEvaluator evaluator,
                                   SheetDefinition definition, ImportResult result) {
        Row header = sheet.getRow(0);
        if (header == null) {
            int rows = countDataRows(sheet, formatter, evaluator);
            if (rows == 0) {
                result.addNotice(sheet.getSheetName(), "Worksheet is empty.");
            } else {
                result.addNotice(sheet.getSheetName(), "Worksheet has question rows but no header row.");
                for (int i = 0; i < rows; i++) {
                    result.totalQuestionsDetected++;
                    result.addFailure("", sheet.getSheetName(),
                            "Cannot import a record because the header row is missing.");
                }
            }
            return Collections.emptyList();
        }
        Map<String, Integer> columns = new HashMap<>();
        for (Cell cell : header) {
            String name = cellText(cell, formatter, evaluator).trim();
            if (!name.isEmpty()) {
                columns.put(normalizeHeader(name), cell.getColumnIndex());
            }
        }
        List<String> missing = new ArrayList<>();
        for (String required : definition.requiredHeaders) {
            if (!columns.containsKey(normalizeHeader(required))) {
                missing.add(required);
            }
        }
        if (!missing.isEmpty()) {
            result.addNotice(sheet.getSheetName(), "Missing required column headers: " + String.join(", ", missing) + ".");
            int rows = countDataRows(sheet, formatter, evaluator);
            for (int i = 0; i < rows; i++) {
                result.totalQuestionsDetected++;
                result.addFailure("", sheet.getSheetName(), "Cannot import a record because required headers are missing.");
            }
            return Collections.emptyList();
        }

        List<ExcelRow> records = new ArrayList<>();
        for (int rowIndex = 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null || isEmpty(row, formatter, evaluator)) {
                continue;
            }
            Map<String, String> values = new HashMap<>();
            for (Map.Entry<String, Integer> column : columns.entrySet()) {
                Cell cell = row.getCell(column.getValue());
                values.put(column.getKey(), cellText(cell, formatter, evaluator));
            }
            String id = trimmed(values.get(normalizeHeader("Question_ID")));
            records.add(new ExcelRow(id.isEmpty() ? null : id, rowIndex + 1, values));
        }
        if (records.isEmpty()) {
            result.addNotice(sheet.getSheetName(), "Worksheet contains no question records.");
        }
        return records;
    }

    private List<QuestionGroup> groupRows(List<ExcelRow> rows) {
        Map<String, QuestionGroup> groups = new LinkedHashMap<>();
        int missingIdRow = 0;
        for (ExcelRow row : rows) {
            String key = row.questionId == null ? "__missing_" + missingIdRow++ : row.questionId;
            QuestionGroup group = groups.get(key);
            if (group == null) {
                group = new QuestionGroup(row.questionId);
                groups.put(key, group);
            }
            group.rows.add(row);
        }
        return new ArrayList<>(groups.values());
    }

    private TestQuestion mapQuestion(SheetDefinition definition, QuestionGroup group) {
        switch (definition.sheetName) {
            case "Single_MCQ":
                return mapMcq(group, false);
            case "Multiple_MCQ":
                return mapMcq(group, true);
            case "Yes_No":
                return mapStatements(group, "YES_NO", "YES", "NO");
            case "True_False":
                return mapStatements(group, "TRUE_FALSE", "TRUE", "FALSE");
            case "Matching":
                return mapMatching(group);
            case "Dropdown_Blanks":
                return mapDropdown(group);
            case "Sentence_Completion":
                return mapSentenceCompletion(group);
            case "Image_Questions":
                return mapImageQuestion(group);
            default:
                throw new IllegalArgumentException("Unsupported question type.");
        }
    }

    private TestQuestion mapMcq(QuestionGroup group, boolean multiple) {
        return mapMcq(group, multiple, multiple ? "Correct_Options" : "Correct_Option");
    }

    private TestQuestion mapMcq(QuestionGroup group, boolean multiple, String correctColumn) {
        ExcelRow row = group.rows.get(0);
        String questionText = required(row, "Question_Text", "Question text is empty.");
        List<Choice> choices = readChoices(row, "Option_Count", "Additional_Options", OPTION_COLUMNS);
        List<String> correct = parseReferences(required(row, correctColumn, "Correct answer is missing."));
        JsonArray options = new JsonArray();
        for (Choice choice : choices) {
            addItem(options, choice.id, choice.text);
        }
        validateCorrectReferences(correct, choices);
        JsonArray correctIds = new JsonArray();
        for (String id : correct) {
            correctIds.add(id);
        }
        JsonObject data = new JsonObject();
        data.add("options", options);
        JsonObject key = new JsonObject();
        key.add("correctOptionIds", correctIds);
        return question(multiple ? "MULTI_MCQ" : "SINGLE_MCQ", questionText, data, key);
    }

    private TestQuestion mapStatements(QuestionGroup group, String type, String first, String second) {
        JsonArray statements = new JsonArray();
        JsonObject answers = new JsonObject();
        Set<String> ids = new HashSet<>();
        for (ExcelRow row : group.rows) {
            String id = required(row, "Statement_ID", "Statement_ID is missing.");
            requireUniqueId(ids, id, "Statement_ID");
            String text = required(row, "Statement_Text", "Statement text is empty.");
            String answer = required(row, "Correct_Answer", "Correct_Answer is missing.")
                    .toUpperCase(Locale.ROOT);
            if (!first.equals(answer) && !second.equals(answer)) {
                throw new IllegalArgumentException("Correct_Answer must be " + first + " or " + second + ".");
            }
            addItem(statements, id, text);
            answers.addProperty(id, answer);
        }
        JsonObject data = new JsonObject();
        data.add("statements", statements);
        JsonObject key = new JsonObject();
        key.add("answers", answers);
        return question(type, parentQuestion(group), data, key);
    }

    private TestQuestion mapMatching(QuestionGroup group) {
        JsonArray leftItems = new JsonArray();
        JsonArray rightItems = new JsonArray();
        JsonObject matches = new JsonObject();
        Set<String> pairIds = new HashSet<>();
        Set<String> leftIds = new HashSet<>();
        Set<String> rightIds = new HashSet<>();
        for (ExcelRow row : group.rows) {
            String pairId = required(row, "Pair_ID", "Pair_ID is missing.");
            requireUniqueId(pairIds, pairId, "Pair_ID");
            String leftId = "L_" + pairId;
            String rightId = "R_" + pairId;
            String left = required(row, "Left_Item", "Left_Item is empty.");
            String right = required(row, "Right_Item", "Right_Item is empty.");
            requireUniqueId(leftIds, leftId, "Pair_ID");
            requireUniqueId(rightIds, rightId, "Pair_ID");
            addItem(leftItems, leftId, left);
            addItem(rightItems, rightId, right);
            matches.addProperty(leftId, rightId);
        }
        JsonObject data = new JsonObject();
        data.add("leftItems", leftItems);
        data.add("rightItems", rightItems);
        JsonObject key = new JsonObject();
        key.add("matches", matches);
        return question("MATCH", groupText(group, "Question_Text", "Question text is empty."),
                data, key);
    }

    private TestQuestion mapDropdown(QuestionGroup group) {
        JsonArray blanks = new JsonArray();
        JsonObject selections = new JsonObject();
        Set<String> blankIds = new HashSet<>();
        for (ExcelRow row : group.rows) {
            String blankId = required(row, "Blank_ID", "Blank_ID is missing.");
            requireUniqueId(blankIds, blankId, "Blank_ID");
            String text = required(row, "Blank_Text", "Blank_Text is empty.");
            List<Choice> choices = readChoices(row, "Choice_Count", "Additional_Choices", CHOICE_COLUMNS);
            String correct = normalizeReference(required(row, "Correct_Choice", "Correct_Choice is missing."));
            validateCorrectReferences(Collections.singletonList(correct), choices);
            JsonObject blank = new JsonObject();
            blank.addProperty("id", blankId);
            blank.addProperty("prompt", text);
            JsonArray choiceItems = new JsonArray();
            for (Choice choice : choices) {
                addItem(choiceItems, choice.id, choice.text);
            }
            blank.add("choices", choiceItems);
            blanks.add(blank);
            selections.addProperty(blankId, correct);
        }
        JsonObject data = new JsonObject();
        data.add("blanks", blanks);
        JsonObject key = new JsonObject();
        key.add("selections", selections);
        return question("DROPDOWN", parentQuestion(group), data, key);
    }

    private TestQuestion mapSentenceCompletion(QuestionGroup group) {
        JsonArray blanks = new JsonArray();
        JsonObject acceptedAnswers = new JsonObject();
        Set<String> blankIds = new HashSet<>();
        Boolean caseSensitive = null;
        for (ExcelRow row : group.rows) {
            String blankId = required(row, "Blank_ID", "Blank_ID is missing.");
            requireUniqueId(blankIds, blankId, "Blank_ID");
            JsonObject blank = new JsonObject();
            blank.addProperty("id", blankId);
            blank.addProperty("prompt", required(row, "Blank_Text", "Blank_Text is empty."));
            blanks.add(blank);

            JsonArray accepted = new JsonArray();
            accepted.add(required(row, "Correct_Answer", "Correct_Answer is missing."));
            String alternatives = value(row, "Alternative_Answers");
            for (String answer : splitList(alternatives)) {
                if (!answer.trim().isEmpty()) {
                    accepted.add(answer.trim());
                }
            }
            acceptedAnswers.add(blankId, accepted);

            String rawCase = value(row, "Case_Sensitive");
            if (!rawCase.trim().isEmpty()) {
                boolean parsed = parseBoolean(rawCase, "Case_Sensitive");
                if (caseSensitive != null && caseSensitive.booleanValue() != parsed) {
                    throw new IllegalArgumentException("Case_Sensitive must be consistent across grouped blanks.");
                }
                caseSensitive = parsed;
            }
        }
        JsonObject data = new JsonObject();
        data.add("blanks", blanks);
        data.addProperty("caseSensitive", caseSensitive != null && caseSensitive.booleanValue());
        data.addProperty("ignorePunctuation", false);
        data.addProperty("normalizeWhitespace", true);
        JsonObject key = new JsonObject();
        key.add("acceptedAnswers", acceptedAnswers);
        return question("SENTENCE_COMPLETION", parentQuestion(group), data, key);
    }

    private TestQuestion mapImageQuestion(QuestionGroup group) {
        ExcelRow row = group.rows.get(0);
        String responseType = normalizeResponseType(
                required(row, "Response_Type", "Response_Type is missing."));
        TestQuestionType parsed = TestQuestionType.fromValue(responseType);
        if (parsed == TestQuestionType.IMAGE_BASED) {
            throw new IllegalArgumentException("Response_Type must be a supported non-image question type.");
        }
        TestQuestion inner;
        if (parsed == TestQuestionType.SINGLE_MCQ || parsed == TestQuestionType.MULTI_MCQ) {
            inner = mapMcq(group, parsed == TestQuestionType.MULTI_MCQ, "Correct_Answer");
        } else if (parsed == TestQuestionType.YES_NO) {
            String answer = required(row, "Correct_Answer", "Correct_Answer is missing.")
                    .toUpperCase(Locale.ROOT);
            if (!"YES".equals(answer) && !"NO".equals(answer)) {
                throw new IllegalArgumentException("Correct_Answer must be YES or NO for a Yes/No image question.");
            }
            JsonObject key = new JsonObject();
            key.addProperty("answer", answer);
            inner = question("YES_NO", required(row, "Question_Text", "Question text is empty."),
                    new JsonObject(), key);
        } else if (parsed == TestQuestionType.SENTENCE_COMPLETION) {
            String prompt = required(row, "Question_Text", "Question text is empty.");
            JsonObject blank = new JsonObject();
            blank.addProperty("id", "B1");
            blank.addProperty("prompt", prompt);
            JsonArray blanks = new JsonArray();
            blanks.add(blank);
            JsonObject data = new JsonObject();
            data.add("blanks", blanks);
            data.addProperty("caseSensitive", false);
            data.addProperty("ignorePunctuation", false);
            data.addProperty("normalizeWhitespace", true);
            JsonArray accepted = new JsonArray();
            accepted.add(required(row, "Correct_Answer", "Correct_Answer is missing."));
            JsonObject acceptedAnswers = new JsonObject();
            acceptedAnswers.add("B1", accepted);
            JsonObject key = new JsonObject();
            key.add("acceptedAnswers", acceptedAnswers);
            inner = question("SENTENCE_COMPLETION", prompt, data, key);
        } else if (parsed == TestQuestionType.DROPDOWN) {
            String prompt = required(row, "Question_Text", "Question text is empty.");
            List<Choice> choices = readChoices(row, "Option_Count", "Additional_Options", OPTION_COLUMNS);
            String correct = normalizeReference(required(row, "Correct_Answer", "Correct_Answer is missing."));
            validateCorrectReferences(Collections.singletonList(correct), choices);
            JsonObject blank = new JsonObject();
            blank.addProperty("id", "B1");
            blank.addProperty("prompt", prompt);
            JsonArray choiceItems = new JsonArray();
            for (Choice choice : choices) {
                addItem(choiceItems, choice.id, choice.text);
            }
            blank.add("choices", choiceItems);
            JsonArray blanks = new JsonArray();
            blanks.add(blank);
            JsonObject data = new JsonObject();
            data.add("blanks", blanks);
            JsonObject selections = new JsonObject();
            selections.addProperty("B1", correct);
            JsonObject key = new JsonObject();
            key.add("selections", selections);
            inner = question("DROPDOWN", prompt, data, key);
        } else {
            throw new IllegalArgumentException("The selected image response type cannot be represented by the workbook columns.");
        }
        String imageName = required(row, "Image_File_Name", "Image_File_Name is missing.");
        if (imageName.contains("/") || imageName.contains("\\") || imageName.equals(".")
                || imageName.equals("..")) {
            throw new IllegalArgumentException("Image_File_Name must be a file name, not a path.");
        }
        JsonObject data = GSON.fromJson(inner.getQuestionDataJson(), JsonObject.class);
        data.addProperty("responseType", parsed.name());
        data.addProperty("sourceImageFileName", imageName);
        inner.setQuestionType("IMAGE_BASED");
        inner.setQuestionText(required(row, "Question_Text", "Question text is empty."));
        inner.setQuestionDataJson(GSON.toJson(data));
        return inner;
    }

    private List<StoredTestMedia> extractImage(ExcelRow row,
                                               Map<Integer, List<EmbeddedImage>> imagesByRow,
                                               ServletContext context) throws IOException {
        String imageName = required(row, "Image_File_Name", "Image_File_Name is missing.");
        List<EmbeddedImage> rowImages = imagesByRow.get(row.rowNumber - 1);
        EmbeddedImage selected = null;
        if (rowImages != null && rowImages.size() == 1) {
            selected = rowImages.get(0);
        } else if (rowImages != null && rowImages.size() > 1) {
            throw new IllegalArgumentException("More than one embedded image is anchored to this question row.");
        } else {
            List<EmbeddedImage> matching = findImagesByName(imagesByRow, imageName);
            if (matching.size() == 1) {
                selected = matching.get(0);
            }
        }
        if (selected == null) {
            throw new IllegalArgumentException("No embedded workbook image matches Image_File_Name.");
        }
        StoredTestMedia stored = mediaStorage.store(selected.bytes, context);
        return Collections.singletonList(stored);
    }

    private List<EmbeddedImage> findImagesByName(Map<Integer, List<EmbeddedImage>> imagesByRow, String name) {
        String target = basename(name).toLowerCase(Locale.ROOT);
        List<EmbeddedImage> matches = new ArrayList<>();
        for (List<EmbeddedImage> rowImages : imagesByRow.values()) {
            for (EmbeddedImage image : rowImages) {
                if (basename(image.packageName).equalsIgnoreCase(target)) {
                    matches.add(image);
                }
            }
        }
        return matches;
    }

    private Map<Integer, List<EmbeddedImage>> readEmbeddedImages(XSSFSheet sheet) {
        Map<Integer, List<EmbeddedImage>> result = new HashMap<>();
        XSSFDrawing drawing = sheet.getDrawingPatriarch();
        if (drawing == null) {
            return result;
        }
        for (XSSFShape shape : drawing.getShapes()) {
            if (shape instanceof XSSFPicture) {
                XSSFPicture picture = (XSSFPicture) shape;
                XSSFPictureData pictureData = picture.getPictureData();
                if (pictureData != null && picture.getClientAnchor() != null) {
                    int row = picture.getClientAnchor().getRow1();
                    String partName = pictureData.getPackagePart().getPartName().getName();
                    result.computeIfAbsent(row, ignored -> new ArrayList<EmbeddedImage>())
                            .add(new EmbeddedImage(pictureData.getData(), partName));
                }
            }
        }
        return result;
    }

    private List<Choice> readChoices(ExcelRow row, String countColumn, String additionalColumn,
                                     List<String> optionColumns) {
        List<Choice> choices = new ArrayList<>();
        for (int i = 0; i < optionColumns.size(); i++) {
            String text = value(row, optionColumns.get(i));
            if (!text.trim().isEmpty()) {
                choices.add(new Choice(String.valueOf((char) ('A' + i)), text.trim()));
            }
        }
        int additionalIndex = 0;
        for (String text : splitList(value(row, additionalColumn))) {
            if (!text.trim().isEmpty()) {
                choices.add(new Choice(String.valueOf((char) ('A' + optionColumns.size()
                        + additionalIndex++)), text.trim()));
            }
        }
        String rawCount = value(row, countColumn);
        if (!rawCount.trim().isEmpty()) {
            int count;
            try {
                count = new BigDecimal(rawCount.trim()).intValueExact();
            } catch (NumberFormatException | ArithmeticException ex) {
                throw new IllegalArgumentException(countColumn + " must be a whole number.");
            }
            if (count != choices.size()) {
                throw new IllegalArgumentException(countColumn + " does not match the number of populated choices.");
            }
        }
        return choices;
    }

    private void validateCorrectReferences(List<String> references, List<Choice> choices) {
        Set<String> valid = new HashSet<>();
        for (Choice choice : choices) {
            valid.add(choice.id);
        }
        Set<String> seen = new HashSet<>();
        for (String reference : references) {
            if (!valid.contains(reference)) {
                throw new IllegalArgumentException("Correct answer references missing option " + reference + ".");
            }
            if (!seen.add(reference)) {
                throw new IllegalArgumentException("Correct answer contains duplicate option " + reference + ".");
            }
        }
    }

    private List<String> parseReferences(String raw) {
        List<String> values = new ArrayList<>();
        for (String value : splitList(raw)) {
            String reference = normalizeReference(value);
            if (!reference.isEmpty()) {
                values.add(reference);
            }
        }
        return values;
    }

    private String normalizeReference(String raw) {
        String value = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        if (value.startsWith("OPTION_")) {
            value = value.substring("OPTION_".length());
        } else if (value.startsWith("OPTION ")) {
            value = value.substring("OPTION ".length());
        }
        return value;
    }

    private String parentQuestion(QuestionGroup group) {
        String question = "";
        for (ExcelRow row : group.rows) {
            String value = value(row, "Parent_Question");
            if (value.trim().isEmpty()) {
                continue;
            }
            if (!question.isEmpty() && !question.equals(value)) {
                throw new IllegalArgumentException("Parent_Question differs between rows with the same Question_ID.");
            }
            question = value;
        }
        if (question.trim().isEmpty()) {
            throw new IllegalArgumentException("Parent_Question is empty.");
        }
        return question;
    }

    private String groupText(QuestionGroup group, String header, String message) {
        String text = "";
        for (ExcelRow row : group.rows) {
            String value = value(row, header);
            if (value.trim().isEmpty()) {
                continue;
            }
            if (!text.isEmpty() && !text.equals(value)) {
                throw new IllegalArgumentException(header + " differs between rows with the same Question_ID.");
            }
            text = value;
        }
        if (text.trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    private TestQuestion question(String type, String text, JsonObject data, JsonObject key) {
        TestQuestion question = new TestQuestion();
        question.setQuestionType(type);
        question.setQuestionText(text);
        question.setQuestionDataJson(GSON.toJson(data));
        question.setAnswerKeyJson(GSON.toJson(key));
        question.setPoints(BigDecimal.ONE);
        question.setActive(true);
        return question;
    }

    private void addItem(JsonArray items, String id, String text) {
        JsonObject item = new JsonObject();
        item.addProperty("id", id);
        item.addProperty("text", text);
        items.add(item);
    }

    private Set<String> processReviewSheet(XSSFSheet sheet, DataFormatter formatter,
                                           FormulaEvaluator evaluator, ImportResult result) {
        Set<String> reviewIds = new HashSet<>();
        Row header = sheet.getRow(0);
        if (header == null) {
            result.addNotice(sheet.getSheetName(), "Review worksheet is empty.");
            return reviewIds;
        }
        Map<String, Integer> columns = headerColumns(header, formatter, evaluator);
        if (!columns.containsKey(normalizeHeader("Question_ID"))) {
            int rows = countDataRows(sheet, formatter, evaluator);
            result.addNotice(sheet.getSheetName(), "Missing required column header: Question_ID.");
            for (int i = 0; i < rows; i++) {
                result.totalQuestionsDetected++;
                result.addFailure("", sheet.getSheetName(),
                        "Cannot report a review question because Question_ID is missing.");
            }
            return reviewIds;
        }
        List<ExcelRow> rows = readReviewRows(sheet, columns, formatter, evaluator);
        Map<String, List<ExcelRow>> groups = new LinkedHashMap<>();
        int index = 0;
        for (ExcelRow row : rows) {
            String key = row.questionId == null ? "__missing_" + index++ : row.questionId;
            groups.computeIfAbsent(key, ignored -> new ArrayList<ExcelRow>()).add(row);
        }
        if (rows.isEmpty()) {
            result.addNotice(sheet.getSheetName(), "Worksheet contains no questions requiring review.");
        }
        for (Map.Entry<String, List<ExcelRow>> entry : groups.entrySet()) {
            String id = entry.getValue().get(0).questionId;
            if (id == null) {
                result.totalQuestionsDetected++;
                result.addFailure("", "Review_Required", "Question_ID is missing.");
                continue;
            }
            reviewIds.add(id);
            String reason = "";
            for (ExcelRow row : entry.getValue()) {
                reason = firstNonEmpty(reason, value(row, "Review_Reason"),
                        value(row, "Reason"), value(row, "Review_Notes"), value(row, "Notes"));
            }
            result.totalQuestionsDetected++;
            result.addSkipped(id, "Review_Required",
                    reason.isEmpty() ? "Question requires manual review." : reason);
        }
        return reviewIds;
    }

    private List<ExcelRow> readReviewRows(XSSFSheet sheet, Map<String, Integer> columns,
                                         DataFormatter formatter, FormulaEvaluator evaluator) {
        List<ExcelRow> rows = new ArrayList<>();
        for (int i = 1; i <= sheet.getLastRowNum(); i++) {
            Row row = sheet.getRow(i);
            if (row == null || isEmpty(row, formatter, evaluator)) {
                continue;
            }
            Map<String, String> values = new HashMap<>();
            for (Map.Entry<String, Integer> column : columns.entrySet()) {
                values.put(column.getKey(), cellText(row.getCell(column.getValue()), formatter, evaluator));
            }
            String id = trimmed(values.get(normalizeHeader("Question_ID")));
            rows.add(new ExcelRow(id.isEmpty() ? null : id, i + 1, values));
        }
        return rows;
    }

    private void processUnsupportedSheet(XSSFSheet sheet, DataFormatter formatter,
                                         FormulaEvaluator evaluator, ImportResult result) {
        List<String> ids = new ArrayList<>();
        Row header = sheet.getRow(0);
        if (header != null) {
            Map<String, Integer> columns = headerColumns(header, formatter, evaluator);
            Integer idColumn = columns.get(normalizeHeader("Question_ID"));
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row != null && !isEmpty(row, formatter, evaluator)) {
                    String id = idColumn == null ? "" : cellText(row.getCell(idColumn), formatter, evaluator).trim();
                    if (!id.isEmpty() && !ids.contains(id)) {
                        ids.add(id);
                    } else if (id.isEmpty()) {
                        ids.add("");
                    }
                }
            }
        }
        if (ids.isEmpty()) {
            result.addNotice(sheet.getSheetName(), "Unsupported question worksheet.");
            return;
        }
        for (String id : ids) {
            result.totalQuestionsDetected++;
            result.addFailure(id, sheet.getSheetName(), "Unsupported question type worksheet.");
        }
    }

    private Map<String, Integer> headerColumns(Row header, DataFormatter formatter, FormulaEvaluator evaluator) {
        Map<String, Integer> columns = new HashMap<>();
        for (Cell cell : header) {
            String name = cellText(cell, formatter, evaluator).trim();
            if (!name.isEmpty()) {
                columns.put(normalizeHeader(name), cell.getColumnIndex());
            }
        }
        return columns;
    }

    private int countDataRows(XSSFSheet sheet, DataFormatter formatter, FormulaEvaluator evaluator) {
        int count = 0;
        for (int i = 1; i <= sheet.getLastRowNum(); i++) {
            Row row = sheet.getRow(i);
            if (row != null && !isEmpty(row, formatter, evaluator)) {
                count++;
            }
        }
        return count;
    }

    private boolean isEmpty(Row row, DataFormatter formatter, FormulaEvaluator evaluator) {
        for (Cell cell : row) {
            if (!cellText(cell, formatter, evaluator).trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private String cellText(Cell cell, DataFormatter formatter, FormulaEvaluator evaluator) {
        return cell == null ? "" : formatter.formatCellValue(cell, evaluator);
    }

    private String required(ExcelRow row, String header, String message) {
        String value = value(row, header);
        if (value.trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return value;
    }

    private String value(ExcelRow row, String header) {
        return row.values.getOrDefault(normalizeHeader(header), "");
    }

    private String trimmed(String value) {
        return value == null ? "" : value.trim();
    }

    private List<String> splitList(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return Collections.emptyList();
        }
        return Arrays.asList(LIST_SEPARATOR.split(raw.trim()));
    }

    private String firstNonEmpty(String... values) {
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) {
                return value.trim();
            }
        }
        return "";
    }

    private boolean parseBoolean(String value, String field) {
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if ("true".equals(normalized) || "yes".equals(normalized) || "1".equals(normalized)) {
            return true;
        }
        if ("false".equals(normalized) || "no".equals(normalized) || "0".equals(normalized)) {
            return false;
        }
        throw new IllegalArgumentException(field + " must be Yes/No or True/False.");
    }

    private void requireUniqueId(Set<String> ids, String id, String field) {
        if (!id.matches("[A-Za-z0-9_-]{1,40}")) {
            throw new IllegalArgumentException(field + " must use letters, numbers, underscores, or hyphens.");
        }
        if (!ids.add(id)) {
            throw new IllegalArgumentException(field + " must be unique within its question.");
        }
    }

    private String normalizeHeader(String header) {
        return header.trim().toUpperCase(Locale.ROOT);
    }

    private String normalizeResponseType(String value) {
        String normalized = value.trim().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        if ("SINGLE".equals(normalized) || "SINGLE_ANSWER".equals(normalized)
                || "SINGLE_ANSWER_MCQ".equals(normalized) || "MCQ".equals(normalized)) {
            return "SINGLE_MCQ";
        }
        if ("MULTIPLE".equals(normalized) || "MULTIPLE_ANSWER".equals(normalized)
                || "MULTIPLE_ANSWER_MCQ".equals(normalized)) {
            return "MULTI_MCQ";
        }
        if ("MATCHING".equals(normalized)) {
            return "MATCH";
        }
        if ("DROPDOWN_BLANKS".equals(normalized) || "DROPDOWN_FILL_IN_THE_BLANK".equals(normalized)) {
            return "DROPDOWN";
        }
        return normalized;
    }

    private String basename(String path) {
        int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return path.substring(slash + 1);
    }

    private SheetDefinition findDefinition(String name) {
        for (SheetDefinition definition : SUPPORTED_SHEETS.values()) {
            if (definition.sheetName.equalsIgnoreCase(name)) {
                return definition;
            }
        }
        return null;
    }

    private static Map<String, SheetDefinition> createSheetDefinitions() {
        Map<String, SheetDefinition> definitions = new LinkedHashMap<>();
        addDefinition(definitions, "Single_MCQ", false, true,
                "Question_ID", "Question_Text", "Option_Count", "Additional_Options", "Correct_Option");
        addDefinition(definitions, "Multiple_MCQ", false, true,
                "Question_ID", "Question_Text", "Option_Count", "Additional_Options", "Correct_Options");
        addDefinition(definitions, "Yes_No", true,
                "Question_ID", "Parent_Question", "Statement_ID", "Statement_Text", "Correct_Answer");
        addDefinition(definitions, "True_False", true,
                "Question_ID", "Parent_Question", "Statement_ID", "Statement_Text", "Correct_Answer");
        addDefinition(definitions, "Matching", true,
                "Question_ID", "Question_Text", "Pair_ID", "Left_Item", "Right_Item");
        addDefinition(definitions, "Dropdown_Blanks", true, CHOICE_COLUMNS,
                "Question_ID", "Parent_Question", "Blank_ID", "Blank_Text", "Choice_Count",
                "Additional_Choices", "Correct_Choice");
        addDefinition(definitions, "Sentence_Completion", true,
                "Question_ID", "Parent_Question", "Blank_ID", "Blank_Text", "Correct_Answer",
                "Alternative_Answers", "Case_Sensitive");
        addDefinition(definitions, "Image_Questions", false, true,
                "Question_ID", "Question_Text", "Image_File_Name", "Response_Type", "Option_Count",
                "Additional_Options", "Correct_Answer");
        return definitions;
    }

    private static void addDefinition(Map<String, SheetDefinition> definitions, String name,
                                      boolean grouped, String... requiredHeaders) {
        List<String> required = new ArrayList<>(Arrays.asList(requiredHeaders));
        definitions.put(name.toUpperCase(Locale.ROOT), new SheetDefinition(name, grouped, required));
    }

    private static void addDefinition(Map<String, SheetDefinition> definitions, String name,
                                      boolean grouped, boolean withOptions, String... requiredHeaders) {
        List<String> required = new ArrayList<>(Arrays.asList(requiredHeaders));
        if (withOptions) {
            required.addAll(OPTION_COLUMNS);
        }
        definitions.put(name.toUpperCase(Locale.ROOT), new SheetDefinition(name, grouped, required));
    }

    private static void addDefinition(Map<String, SheetDefinition> definitions, String name,
                                      boolean grouped, List<String> optionColumns, String... requiredHeaders) {
        List<String> required = new ArrayList<>(Arrays.asList(requiredHeaders));
        required.addAll(optionColumns);
        definitions.put(name.toUpperCase(Locale.ROOT), new SheetDefinition(name, grouped, required));
    }

    private void cleanupStagedMedia(ImportResult result, Throwable original) {
        for (List<StoredTestMedia> media : result.mediaByQuestion) {
            for (StoredTestMedia item : media) {
                try {
                    mediaStorage.deleteUncommitted(item);
                } catch (IOException cleanupError) {
                    original.addSuppressed(cleanupError);
                }
            }
        }
    }

    private static final class SheetDefinition {
        private final String sheetName;
        private final boolean grouped;
        private final List<String> requiredHeaders;

        private SheetDefinition(String sheetName, boolean grouped, List<String> requiredHeaders) {
            this.sheetName = sheetName;
            this.grouped = grouped;
            this.requiredHeaders = requiredHeaders;
        }
    }

    private static final class ExcelRow {
        private final String questionId;
        private final int rowNumber;
        private final Map<String, String> values;

        private ExcelRow(String questionId, int rowNumber, Map<String, String> values) {
            this.questionId = questionId;
            this.rowNumber = rowNumber;
            this.values = values;
        }
    }

    private static final class QuestionGroup {
        private final String questionId;
        private final List<ExcelRow> rows = new ArrayList<>();

        private QuestionGroup(String questionId) {
            this.questionId = questionId;
        }
    }

    private static final class Choice {
        private final String id;
        private final String text;

        private Choice(String id, String text) {
            this.id = id;
            this.text = text;
        }
    }

    private static final class EmbeddedImage {
        private final byte[] bytes;
        private final String packageName;

        private EmbeddedImage(byte[] bytes, String packageName) {
            this.bytes = bytes;
            this.packageName = packageName;
        }
    }

    public static final class ImportResult {
        private int totalQuestionsDetected;
        private int importedQuestions;
        private int failedQuestions;
        private int skippedQuestions;
        private int manualReviewQuestions;
        private final List<ImportIssue> details = new ArrayList<>();
        private final List<TestQuestion> questions = new ArrayList<>();
        private final List<List<StoredTestMedia>> mediaByQuestion = new ArrayList<>();
        private final List<String> questionIds = new ArrayList<>();

        public int getTotalQuestionsDetected() {
            return totalQuestionsDetected;
        }

        public int getImportedQuestions() {
            return importedQuestions;
        }

        public int getFailedQuestions() {
            return failedQuestions;
        }

        public int getSkippedQuestions() {
            return skippedQuestions;
        }

        public int getManualReviewQuestions() {
            return manualReviewQuestions;
        }

        public List<ImportIssue> getDetails() {
            return details;
        }

        public List<TestQuestion> getQuestions() {
            return questions;
        }

        public List<List<StoredTestMedia>> getMediaByQuestion() {
            return mediaByQuestion;
        }

        public void addQuestion(String sourceId, TestQuestion question, List<StoredTestMedia> media) {
            questions.add(question);
            mediaByQuestion.add(media);
            questionIds.add(sourceId);
        }

        public void markImported() {
            importedQuestions = questions.size();
        }

        public void markDatabaseFailure(String reason) {
            for (String questionId : questionIds) {
                addFailure(questionId, "Database", "Transaction rolled back: " + reason);
            }
            importedQuestions = 0;
            questions.clear();
            mediaByQuestion.clear();
            questionIds.clear();
        }

        public void addFailure(String questionId, String sheet, String reason) {
            failedQuestions++;
            details.add(new ImportIssue(questionId, sheet, reason, false, true));
        }

        public void addSkipped(String questionId, String sheet, String reason) {
            skippedQuestions++;
            manualReviewQuestions++;
            details.add(new ImportIssue(questionId, sheet, reason, true, false));
        }

        public void addNotice(String sheet, String message) {
            details.add(new ImportIssue("", sheet, message, false, false));
        }
    }

    public static final class ImportIssue {
        private final String questionId;
        private final String sheet;
        private final String reason;
        private final boolean skipped;
        private final boolean failure;

        private ImportIssue(String questionId, String sheet, String reason, boolean skipped, boolean failure) {
            this.questionId = questionId;
            this.sheet = sheet;
            this.reason = reason;
            this.skipped = skipped;
            this.failure = failure;
        }

        public String getQuestionId() {
            return questionId;
        }

        public String getSheet() {
            return sheet;
        }

        public String getReason() {
            return reason;
        }

        public boolean isSkipped() {
            return skipped;
        }

        public boolean isFailure() {
            return failure;
        }
    }
}
