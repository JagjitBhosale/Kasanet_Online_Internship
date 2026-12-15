package com.onlineinternshipin.utility;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonParseException;
import com.onlineinternshipin.model.TestQuestionOption;
import com.onlineinternshipin.model.TestQuestionType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.math.BigDecimal;
import java.math.RoundingMode;

public final class TestQuestionData {
    private static final Gson GSON = new Gson();
    private static final Set<String> ANSWER_FIELDS;
    private static final Set<String> QUESTION_GRADING_FIELDS;

    static {
        Set<String> fields = new HashSet<>();
        fields.add("answerkey");
        fields.add("correctanswer");
        fields.add("correctoption");
        fields.add("correctoptionids");
        fields.add("acceptedanswers");
        ANSWER_FIELDS = Collections.unmodifiableSet(fields);
        Set<String> gradingFields = new HashSet<>(fields);
        gradingFields.add("answer");
        gradingFields.add("correct");
        gradingFields.add("iscorrect");
        gradingFields.add("solution");
        gradingFields.add("correctmatches");
        gradingFields.add("correctselections");
        gradingFields.add("answers");
        gradingFields.add("acceptedanswers");
        gradingFields.add("gradingkey");
        QUESTION_GRADING_FIELDS = Collections.unmodifiableSet(gradingFields);
    }

    private TestQuestionData() {
        throw new UnsupportedOperationException("TestQuestionData is a utility class.");
    }

    public static String buildMcqData(List<TestQuestionOption> options) {
        JsonObject data = new JsonObject();
        JsonArray optionArray = new JsonArray();
        for (TestQuestionOption option : options) {
            JsonObject item = new JsonObject();
            item.addProperty("id", option.getOptionId());
            item.addProperty("text", option.getText());
            optionArray.add(item);
        }
        data.add("options", optionArray);
        return GSON.toJson(data);
    }

    public static String buildMcqAnswerKey(List<String> correctOptionIds) {
        JsonObject key = new JsonObject();
        JsonArray ids = new JsonArray();
        for (String id : correctOptionIds) {
            ids.add(id);
        }
        key.add("correctOptionIds", ids);
        return GSON.toJson(key);
    }

    public static List<String> validate(String questionType, String questionDataJson,
                                        String answerKeyJson, int mediaCount) {
        List<String> errors = new ArrayList<>();
        TestQuestionType type;
        try {
            type = TestQuestionType.fromValue(questionType);
        } catch (IllegalArgumentException ex) {
            errors.add(ex.getMessage());
            return errors;
        }

        JsonObject data;
        JsonObject key;
        try {
            data = parseObject(questionDataJson, "Question data");
            key = parseObject(answerKeyJson, "Answer key");
        } catch (IllegalArgumentException ex) {
            errors.add(ex.getMessage());
            return errors;
        }

        if (containsRestrictedQuestionField(data)) {
            errors.add("Question display data must not contain answer or grading fields.");
        }
        validateShape(type, data, key, mediaCount, errors);
        return errors;
    }

    public static void validateOrThrow(String questionType, String questionText,
                                       String questionDataJson, String answerKeyJson,
                                       int mediaCount) {
        if (questionText == null || questionText.trim().isEmpty()) {
            throw new IllegalArgumentException("Question text is required.");
        }
        List<String> errors = validate(questionType, questionDataJson, answerKeyJson, mediaCount);
        if (!errors.isEmpty()) {
            throw new IllegalArgumentException(joinErrors(errors));
        }
    }

    public static List<TestQuestionOption> readOptions(String questionDataJson,
                                                       String answerKeyJson) {
        JsonObject data = parseObject(questionDataJson, "Question data");
        Set<String> correctIds = new HashSet<>();
        if (answerKeyJson != null && !answerKeyJson.trim().isEmpty()) {
            JsonObject key = parseObject(answerKeyJson, "Answer key");
            JsonElement ids = key.get("correctOptionIds");
            if (ids != null && ids.isJsonArray()) {
                for (JsonElement id : ids.getAsJsonArray()) {
                    if (id.isJsonPrimitive()) {
                        correctIds.add(id.getAsString());
                    }
                }
            }
        }
        JsonElement optionsElement = data.get("options");
        if (optionsElement == null || !optionsElement.isJsonArray()) {
            return Collections.emptyList();
        }
        List<TestQuestionOption> options = new ArrayList<>();
        for (JsonElement element : optionsElement.getAsJsonArray()) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject option = element.getAsJsonObject();
            String id = stringValue(option.get("id"));
            String text = stringValue(option.get("text"));
            if (id != null && text != null) {
                options.add(new TestQuestionOption(id, text, correctIds.contains(id)));
            }
        }
        return options;
    }

    public static String forStudent(String questionDataJson) {
        JsonObject data = parseObject(questionDataJson, "Question data");
        removeStudentRestrictedFields(data);
        return GSON.toJson(data);
    }

    public static List<String> validateResponse(String questionType, String questionDataJson,
                                                String responseJson) {
        List<String> errors = new ArrayList<>();
        TestQuestionType type;
        JsonObject data;
        JsonObject response;
        try {
            type = TestQuestionType.fromValue(questionType);
            data = parseObject(questionDataJson, "Question data");
            response = parseObject(responseJson, "Response");
        } catch (IllegalArgumentException ex) {
            errors.add(ex.getMessage());
            return errors;
        }
        if (containsAnswerField(response)) {
            errors.add("Response contains a field reserved for grading data.");
            return errors;
        }
        validateResponseShape(type, data, response, errors);
        return errors;
    }

    public static boolean isCorrect(String questionType, String questionDataJson,
                                    String answerKeyJson, String responseJson) {
        return scoreFraction(questionType, questionDataJson, answerKeyJson, responseJson)
                .compareTo(BigDecimal.ONE) == 0;
    }

    public static BigDecimal scoreFraction(String questionType, String questionDataJson,
                                           String answerKeyJson, String responseJson) {
        TestQuestionType type = TestQuestionType.fromValue(questionType);
        JsonObject data = parseObject(questionDataJson, "Question data");
        JsonObject key = parseObject(answerKeyJson, "Answer key");
        JsonObject response = parseObject(responseJson, "Response");
        if (type == TestQuestionType.IMAGE_BASED) {
            type = TestQuestionType.fromValue(requiredString(data, "responseType"));
        }

        switch (type) {
            case SINGLE_MCQ:
            case MULTI_MCQ:
                return fraction(canonicalStringSet(key.getAsJsonArray("correctOptionIds"))
                        .equals(canonicalStringSet(response.getAsJsonArray("selectedOptionIds"))) ? 1 : 0, 1);
            case YES_NO:
            case TRUE_FALSE:
                if (key.has("answers") && response.has("answers")) {
                    return scoreMap(key.getAsJsonObject("answers"), response.getAsJsonObject("answers"), true);
                }
                return fraction(requiredString(key, "answer")
                        .equalsIgnoreCase(requiredString(response, "answer")) ? 1 : 0, 1);
            case MATCH:
                return scoreMap(key.getAsJsonObject("matches"), response.getAsJsonObject("matches"), false);
            case DROPDOWN:
                return scoreMap(key.getAsJsonObject("selections"), response.getAsJsonObject("selections"), false);
            case SENTENCE_COMPLETION:
                return scoreSentenceCompletion(data, key, response);
            default:
                throw new IllegalArgumentException("Unsupported response type.");
        }
    }

    public static String formatAnswer(String questionType, String questionDataJson,
                                      String answerJson) {
        if (answerJson == null || answerJson.trim().isEmpty()) {
            return "Not Attempted";
        }
        List<String> items = formatAnswerItems(questionType, questionDataJson, answerJson);
        TestQuestionType type = TestQuestionType.fromValue(questionType);
        if (type == TestQuestionType.IMAGE_BASED) {
            type = TestQuestionType.fromValue(requiredString(
                    parseObject(questionDataJson, "Question data"), "responseType"));
        }
        return String.join(type == TestQuestionType.SINGLE_MCQ
                || type == TestQuestionType.MULTI_MCQ ? ", " : "; ", items);
    }

    public static List<String> formatAnswerItems(String questionType, String questionDataJson,
                                                 String answerJson) {
        if (answerJson == null || answerJson.trim().isEmpty()) {
            return Collections.singletonList("Not Attempted");
        }
        TestQuestionType type = TestQuestionType.fromValue(questionType);
        JsonObject data = parseObject(questionDataJson, "Question data");
        JsonObject answer = parseObject(answerJson, "Answer");
        if (type == TestQuestionType.IMAGE_BASED) {
            type = TestQuestionType.fromValue(requiredString(data, "responseType"));
        }

        if (type == TestQuestionType.SINGLE_MCQ || type == TestQuestionType.MULTI_MCQ) {
            JsonElement idsElement = answer.has("selectedOptionIds")
                    ? answer.get("selectedOptionIds") : answer.get("correctOptionIds");
            if (idsElement == null || !idsElement.isJsonArray()) {
                return Collections.singletonList("Not Attempted");
            }
            List<String> labels = new ArrayList<>();
            for (JsonElement id : idsElement.getAsJsonArray()) {
                String optionDisplay = findOptionDisplay(data, id.getAsString());
                labels.add(optionDisplay == null ? "Unavailable option" : optionDisplay);
            }
            return answerItemsOrNotAttempted(labels);
        }
        if (type == TestQuestionType.YES_NO) {
            if (answer.has("answers")) {
                return answerItemsOrNotAttempted(formatStatementAnswerItems(
                        data, answer.getAsJsonObject("answers")));
            }
            return Collections.singletonList(displayStatementChoice(
                    requiredString(answer, "answer")));
        }
        if (type == TestQuestionType.TRUE_FALSE) {
            return answerItemsOrNotAttempted(formatStatementAnswerItems(
                    data, answer.getAsJsonObject("answers")));
        }
        if (type == TestQuestionType.MATCH) {
            JsonObject matches = answer.getAsJsonObject("matches");
            List<String> pairs = new ArrayList<>();
            JsonArray leftItems = data.getAsJsonArray("leftItems");
            for (JsonElement element : leftItems) {
                JsonObject item = element.getAsJsonObject();
                String leftId = stringValue(item.get("id"));
                String left = stringValue(item.get("text"));
                JsonElement selected = matches.get(leftId);
                String right = selected == null || selected.isJsonNull()
                        ? "Not answered"
                        : itemText(data.get("rightItems"), selected.getAsString());
                pairs.add((left == null ? "Item" : left) + " -> "
                        + (right == null ? "Match" : right));
            }
            return answerItemsOrNotAttempted(pairs);
        }
        if (type == TestQuestionType.DROPDOWN) {
            JsonObject selections = answer.getAsJsonObject("selections");
            JsonArray blanks = data.getAsJsonArray("blanks");
            List<String> answers = new ArrayList<>();
            for (JsonElement element : blanks) {
                JsonObject blank = element.getAsJsonObject();
                String id = stringValue(blank.get("id"));
                JsonElement selected = selections.get(id);
                String text = selected == null || selected.isJsonNull()
                        ? "Not answered"
                        : choiceText(blank.get("choices"), selected.getAsString());
                String prompt = stringValue(blank.get("prompt"));
                if (prompt == null) {
                    prompt = stringValue(blank.get("text"));
                }
                if (prompt == null) {
                    prompt = "Blank";
                }
                answers.add(prompt + ": " + (text == null ? "Unavailable option" : text));
            }
            return answerItemsOrNotAttempted(answers);
        }
        if (type == TestQuestionType.SENTENCE_COMPLETION) {
            JsonObject answers = answer.has("answers")
                    ? answer.getAsJsonObject("answers") : firstAcceptedAnswers(answer);
            List<String> entries = new ArrayList<>();
            JsonArray blanks = data.getAsJsonArray("blanks");
            for (JsonElement element : blanks) {
                JsonObject blank = element.getAsJsonObject();
                String id = stringValue(blank.get("id"));
                String prompt = stringValue(blank.get("prompt"));
                if (prompt == null) {
                    prompt = stringValue(blank.get("text"));
                }
                JsonElement value = answers.get(id);
                entries.add((prompt == null ? "Blank" : prompt) + ": "
                        + (value == null || value.isJsonNull()
                                ? "Not answered" : value.getAsString()));
            }
            return answerItemsOrNotAttempted(entries);
        }
        return Collections.singletonList("Not Attempted");
    }

    private static List<String> answerItemsOrNotAttempted(List<String> items) {
        return items.isEmpty() ? Collections.singletonList("Not Attempted") : items;
    }

    private static List<String> formatStatementAnswerItems(JsonObject data, JsonObject answers) {
        List<String> entries = new ArrayList<>();
        JsonArray statements = data.getAsJsonArray("statements");
        if (statements != null) {
            for (int i = 0; i < statements.size(); i++) {
                JsonObject statement = statements.get(i).getAsJsonObject();
                String id = stringValue(statement.get("id"));
                JsonElement answer = answers.get(id);
                String text = stringValue(statement.get("text"));
                entries.add((text == null ? "Statement " + (i + 1) : text)
                        + ": " + (answer == null || answer.isJsonNull()
                                ? "Not answered"
                                : displayStatementChoice(answer.getAsString())));
            }
        }
        return entries;
    }

    private static JsonObject firstAcceptedAnswers(JsonObject answerKey) {
        JsonObject accepted = answerKey.getAsJsonObject("acceptedAnswers");
        JsonObject answers = new JsonObject();
        for (Map.Entry<String, JsonElement> entry : accepted.entrySet()) {
            JsonArray alternatives = entry.getValue().getAsJsonArray();
            if (!alternatives.isEmpty()) {
                answers.add(entry.getKey(), alternatives.get(0));
            }
        }
        return answers;
    }

    private static BigDecimal scoreMap(JsonObject expected, JsonObject supplied, boolean caseInsensitive) {
        int total = expected.size();
        if (total == 0) {
            return BigDecimal.ZERO;
        }
        int matched = 0;
        for (Map.Entry<String, JsonElement> entry : expected.entrySet()) {
            JsonElement value = supplied.get(entry.getKey());
            if (value != null && !value.isJsonNull()
                    && (caseInsensitive
                    ? entry.getValue().getAsString().equalsIgnoreCase(value.getAsString())
                    : entry.getValue().getAsString().equals(value.getAsString()))) {
                matched++;
            }
        }
        return fraction(matched, total);
    }

    private static BigDecimal scoreSentenceCompletion(JsonObject data, JsonObject key,
                                                       JsonObject response) {
        JsonObject expected = key.getAsJsonObject("acceptedAnswers");
        JsonObject supplied = response.getAsJsonObject("answers");
        JsonArray blanks = data.getAsJsonArray("blanks");
        if (blanks == null || blanks.size() == 0) {
            return BigDecimal.ZERO;
        }
        int matched = 0;
        boolean caseSensitive = data.has("caseSensitive") && data.get("caseSensitive").getAsBoolean();
        boolean ignorePunctuation = data.has("ignorePunctuation")
                && data.get("ignorePunctuation").getAsBoolean();
        boolean normalizeWhitespace = !data.has("normalizeWhitespace")
                || data.get("normalizeWhitespace").getAsBoolean();
        for (JsonElement element : blanks) {
            JsonObject blank = element.getAsJsonObject();
            String id = requiredString(blank, "id");
            JsonElement userValue = supplied.get(id);
            JsonElement alternatives = expected.get(id);
            if (userValue == null || !userValue.isJsonPrimitive() || alternatives == null
                    || !alternatives.isJsonArray()) {
                continue;
            }
            String normalizedUser = normalizeSentenceAnswer(userValue.getAsString(), caseSensitive,
                    ignorePunctuation, normalizeWhitespace);
            for (JsonElement alternative : alternatives.getAsJsonArray()) {
                if (alternative.isJsonPrimitive()
                        && normalizedUser.equals(normalizeSentenceAnswer(alternative.getAsString(),
                        caseSensitive, ignorePunctuation, normalizeWhitespace))) {
                    matched++;
                    break;
                }
            }
        }
        return fraction(matched, blanks.size());
    }

    private static String normalizeSentenceAnswer(String value, boolean caseSensitive,
                                                  boolean ignorePunctuation,
                                                  boolean normalizeWhitespace) {
        String normalized = value == null ? "" : value.trim();
        if (normalizeWhitespace) {
            normalized = normalized.replaceAll("\\s+", " ");
        }
        if (ignorePunctuation) {
            normalized = normalized.replaceAll("[\\p{Punct}]", "");
        }
        return caseSensitive ? normalized : normalized.toLowerCase(java.util.Locale.ROOT);
    }

    private static BigDecimal fraction(int numerator, int denominator) {
        return denominator <= 0 ? BigDecimal.ZERO : BigDecimal.valueOf(numerator)
                .divide(BigDecimal.valueOf(denominator), 8, RoundingMode.HALF_UP);
    }

    private static String displayStatementChoice(String answer) {
        switch (answer.toUpperCase(Locale.ROOT)) {
            case "YES":
                return "Yes";
            case "NO":
                return "No";
            case "TRUE":
                return "True";
            case "FALSE":
                return "False";
            default:
                return answer;
        }
    }

    public static JsonObject parseObject(String json, String label) {
        if (json == null || json.trim().isEmpty()) {
            throw new IllegalArgumentException(label + " is required.");
        }
        try {
            JsonElement parsed = JsonParser.parseString(json);
            if (!parsed.isJsonObject()) {
                throw new IllegalArgumentException(label + " must be a JSON object.");
            }
            return parsed.getAsJsonObject();
        } catch (JsonParseException ex) {
            throw new IllegalArgumentException(label + " contains invalid JSON.", ex);
        }
    }

    private static void validateShape(TestQuestionType type, JsonObject data, JsonObject key,
                                      int mediaCount, List<String> errors) {
        if (type == TestQuestionType.IMAGE_BASED) {
            if (mediaCount < 1) {
                errors.add("Image-based questions require at least one uploaded image.");
            }
            try {
                TestQuestionType responseType = TestQuestionType.fromValue(requiredString(data, "responseType"));
                if (responseType == TestQuestionType.IMAGE_BASED) {
                    errors.add("An image question must use a non-image response type.");
                } else {
                    validateShape(responseType, data, key, mediaCount, errors);
                }
            } catch (IllegalArgumentException ex) {
                errors.add("Image-based questions require a supported responseType.");
            }
            return;
        }

        switch (type) {
            case SINGLE_MCQ:
                validateOptionKey(data, key, false, errors);
                break;
            case MULTI_MCQ:
                validateOptionKey(data, key, true, errors);
                break;
            case YES_NO:
                validateStatements(data, key, "YES", "NO", errors);
                break;
            case TRUE_FALSE:
                validateStatements(data, key, "TRUE", "FALSE", errors);
                break;
            case MATCH:
                validateMatching(data, key, errors);
                break;
            case DROPDOWN:
                validateDropdown(data, key, errors);
                break;
            case SENTENCE_COMPLETION:
                validateSentenceCompletion(data, key, errors);
                break;
            default:
                errors.add("Unsupported question type.");
        }
    }

    private static void validateOptionKey(JsonObject data, JsonObject key, boolean multiple,
                                          List<String> errors) {
        JsonArray options = array(data.get("options"), "Question data must contain an options array.", errors);
        if (options == null) {
            return;
        }
        if (options.size() < 2 || options.size() > 10) {
            errors.add(multiple ? "Multiple-answer MCQs must contain between two and ten options."
                    : "Single-answer MCQs must contain between two and ten options.");
        }
        Set<String> optionIds = new HashSet<>();
        for (JsonElement element : options) {
            if (!element.isJsonObject()) {
                errors.add("Each option must be an object with an id and text.");
                continue;
            }
            JsonObject option = element.getAsJsonObject();
            String id = stringValue(option.get("id"));
            String text = stringValue(option.get("text"));
            if (id == null || id.trim().isEmpty() || text == null || text.trim().isEmpty()) {
                errors.add("Every option requires a non-empty id and text.");
            } else if (!optionIds.add(id)) {
                errors.add("Option ids must be unique within a question.");
            }
        }
        JsonArray correctIds = array(key.get("correctOptionIds"),
                "Answer key must contain a correctOptionIds array.", errors);
        if (correctIds == null) {
            return;
        }
        if (correctIds.size() != 1 && !multiple) {
            errors.add("Single-answer MCQs must have exactly one correct option.");
        }
        if (multiple && correctIds.size() < 2) {
            errors.add("Multiple-answer MCQs must have at least two correct options.");
        }
        if (multiple && correctIds.size() > optionIds.size()) {
            errors.add("Correct option count cannot exceed the number of options.");
        }
        Set<String> uniqueCorrect = new HashSet<>();
        for (JsonElement element : correctIds) {
            if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
                errors.add("Correct option ids must be strings.");
                continue;
            }
            String id = element.getAsString();
            if (!optionIds.contains(id)) {
                errors.add("Every correct option must refer to an existing option.");
            } else if (!uniqueCorrect.add(id)) {
                errors.add("Correct option ids must be unique.");
            }
        }
    }

    private static void validateStatements(JsonObject data, JsonObject key, String firstAnswer,
                                           String secondAnswer, List<String> errors) {
        if (!data.has("statements")) {
            if (firstAnswer.equals("YES")) {
                validateLegacyYesNo(key, errors);
            } else {
                errors.add("True/False questions require a statements array.");
            }
            return;
        }
        Set<String> statementIds = itemIds(data.get("statements"), "statements", errors);
        JsonArray statements = array(data.get("statements"), "Question data must contain statements.", errors);
        if (statements != null && statements.size() < 2) {
            errors.add("Statement questions require at least two statements.");
        }
        JsonObject answers = object(key.get("answers"),
                "Answer key must contain an answers object.", errors);
        if (answers == null) {
            return;
        }
        if (answers.size() != statementIds.size()) {
            errors.add("Answer keys must contain one answer for every statement.");
        }
        for (String id : statementIds) {
            String answer = stringValue(answers.get(id));
            if (!firstAnswer.equalsIgnoreCase(answer) && !secondAnswer.equalsIgnoreCase(answer)) {
                errors.add("Statement answer keys must use " + firstAnswer + " or " + secondAnswer + ".");
            }
        }
        for (String id : answers.keySet()) {
            if (!statementIds.contains(id)) {
                errors.add("Statement answer keys contain an unknown statement id.");
            }
        }
    }

    private static void validateSentenceCompletion(JsonObject data, JsonObject key,
                                                   List<String> errors) {
        JsonArray blanks = array(data.get("blanks"),
                "Question data must contain a blanks array.", errors);
        JsonObject acceptedAnswers = object(key.get("acceptedAnswers"),
                "Answer key must contain acceptedAnswers.", errors);
        if (blanks == null || acceptedAnswers == null) {
            return;
        }
        Set<String> blankIds = new HashSet<>();
        for (JsonElement element : blanks) {
            if (!element.isJsonObject()) {
                errors.add("Each sentence blank must be an object.");
                continue;
            }
            JsonObject blank = element.getAsJsonObject();
            String id = stringValue(blank.get("id"));
            String prompt = stringValue(blank.get("prompt"));
            if (id == null || id.trim().isEmpty() || prompt == null || prompt.trim().isEmpty()
                    || !blankIds.add(id)) {
                errors.add("Sentence blanks require unique ids and non-empty prompts.");
                continue;
            }
            JsonArray alternatives = array(acceptedAnswers.get(id),
                    "Each sentence blank requires accepted answers.", errors);
            if (alternatives == null || alternatives.size() == 0) {
                errors.add("Each sentence blank requires at least one accepted answer.");
                continue;
            }
            Set<String> unique = new HashSet<>();
            for (JsonElement alternative : alternatives) {
                String answer = stringValue(alternative);
                if (answer == null || answer.trim().isEmpty() || !unique.add(answer.trim())) {
                    errors.add("Accepted sentence answers must be non-empty and unique.");
                }
            }
        }
        if (blanks.size() == 0 || acceptedAnswers.size() != blankIds.size()) {
            errors.add("Sentence completion requires at least one blank and matching answer keys.");
        }
        for (String id : acceptedAnswers.keySet()) {
            if (!blankIds.contains(id)) {
                errors.add("Sentence answer keys contain an unknown blank id.");
            }
        }
    }

    private static void validateLegacyYesNo(JsonObject key, List<String> errors) {
        String answer = stringValue(key.get("answer"));
        if (!"YES".equalsIgnoreCase(answer) && !"NO".equalsIgnoreCase(answer)) {
            errors.add("Yes/No answer keys must contain answer equal to YES or NO.");
        }
    }

    private static void validateMatching(JsonObject data, JsonObject key, List<String> errors) {
        Set<String> leftIds = itemIds(data.get("leftItems"), "leftItems", errors);
        Set<String> rightIds = itemIds(data.get("rightItems"), "rightItems", errors);
        JsonObject matches = object(key.get("matches"), "Answer key must contain a matches object.", errors);
        if (matches == null) {
            return;
        }
        if (leftIds.size() < 2 || rightIds.size() < 2) {
            errors.add("Matching questions require at least two items on each side.");
        }
        if (matches.size() != leftIds.size()) {
            errors.add("Every left-side matching item must have one answer.");
        }
        Set<String> selectedRightIds = new HashSet<>();
        for (String leftId : leftIds) {
            String rightId = stringValue(matches.get(leftId));
            if (rightId == null || !rightIds.contains(rightId)) {
                errors.add("Matching answers must reference existing right-side items.");
            } else if (!selectedRightIds.add(rightId)) {
                errors.add("Each right-side matching item can be used only once.");
            }
        }
    }

    private static void validateDropdown(JsonObject data, JsonObject key, List<String> errors) {
        JsonArray blanks = array(data.get("blanks"), "Question data must contain a blanks array.", errors);
        JsonObject selections = object(key.get("selections"),
                "Answer key must contain a selections object.", errors);
        if (blanks == null || selections == null) {
            return;
        }
        if (blanks.size() == 0) {
            errors.add("Dropdown questions require at least one blank.");
        }
        Set<String> blankIds = new HashSet<>();
        for (JsonElement element : blanks) {
            if (!element.isJsonObject()) {
                errors.add("Each dropdown blank must be an object.");
                continue;
            }
            JsonObject blank = element.getAsJsonObject();
            String blankId = stringValue(blank.get("id"));
            if (blankId == null || blankId.trim().isEmpty() || !blankIds.add(blankId)) {
                errors.add("Dropdown blank ids must be present and unique.");
                continue;
            }
            JsonArray choices = array(blank.get("choices"),
                    "Each dropdown blank requires a choices array.", errors);
            if (choices == null || choices.size() < 2) {
                errors.add("Each dropdown blank requires at least two choices.");
                continue;
            }
            Set<String> choiceIds = new HashSet<>();
            for (JsonElement choiceElement : choices) {
                if (!choiceElement.isJsonObject()) {
                    errors.add("Each dropdown choice must be an object.");
                    continue;
                }
                JsonObject choice = choiceElement.getAsJsonObject();
                String choiceId = stringValue(choice.get("id"));
                String text = stringValue(choice.get("text"));
                if (choiceId == null || choiceId.trim().isEmpty() || text == null || text.trim().isEmpty()
                        || !choiceIds.add(choiceId)) {
                    errors.add("Dropdown choices require unique ids and non-empty text.");
                }
            }
            String selectedId = stringValue(selections.get(blankId));
            if (selectedId == null || !choiceIds.contains(selectedId)) {
                errors.add("Each dropdown blank must have a valid correct choice.");
            }
        }
        if (selections.size() != blankIds.size()) {
            errors.add("Dropdown answer keys must match the blank ids exactly.");
        }
    }

    private static void validateResponseShape(TestQuestionType type, JsonObject data,
                                              JsonObject response, List<String> errors) {
        if (type == TestQuestionType.IMAGE_BASED) {
            try {
                validateResponseShape(TestQuestionType.fromValue(requiredString(data, "responseType")),
                        data, response, errors);
            } catch (IllegalArgumentException ex) {
                errors.add("Question has an unsupported image response type.");
            }
            return;
        }
        switch (type) {
            case SINGLE_MCQ:
            case MULTI_MCQ:
                JsonArray selected = array(response.get("selectedOptionIds"),
                        "Response must contain selectedOptionIds.", errors);
                JsonArray options = array(data.get("options"),
                        "Question data must contain options.", errors);
                if (selected == null || options == null) {
                    return;
                }
                Set<String> validIds = new HashSet<>();
                for (JsonElement option : options) {
                    if (option.isJsonObject()) {
                        String id = stringValue(option.getAsJsonObject().get("id"));
                        if (id != null) {
                            validIds.add(id);
                        }
                    }
                }
                Set<String> selectedIds = new HashSet<>();
                for (JsonElement element : selected) {
                    if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
                        errors.add("Selected option ids must be strings.");
                    } else if (!validIds.contains(element.getAsString())
                            || !selectedIds.add(element.getAsString())) {
                        errors.add("Response contains an invalid or repeated option id.");
                    }
                }
                if (type == TestQuestionType.SINGLE_MCQ && selected.size() > 1) {
                    errors.add("Single-answer MCQs accept only one selected option.");
                }
                if (selected.size() == 0) {
                    errors.add("Select at least one answer option.");
                }
                break;
            case YES_NO:
                validateStatementResponse(data, response, "YES", "NO", errors);
                break;
            case TRUE_FALSE:
                validateStatementResponse(data, response, "TRUE", "FALSE", errors);
                break;
            case MATCH:
                validateResponseMap(response.get("matches"), data.get("leftItems"),
                        data.get("rightItems"), errors);
                break;
            case DROPDOWN:
                validateDropdownResponse(response.get("selections"), data.get("blanks"), errors);
                break;
            case SENTENCE_COMPLETION:
                validateSentenceResponse(response.get("answers"), data.get("blanks"), errors);
                break;
            default:
                errors.add("Unsupported question type.");
        }
    }

    private static void validateResponseMap(JsonElement responseValue, JsonElement leftValue,
                                            JsonElement rightValue, List<String> errors) {
        JsonObject response = object(responseValue, "Response must contain a matches object.", errors);
        if (response == null) {
            return;
        }
        if (response.size() == 0) {
            errors.add("Select at least one matching answer.");
            return;
        }
        Set<String> leftIds = itemIds(leftValue, "leftItems", errors);
        Set<String> rightIds = itemIds(rightValue, "rightItems", errors);
        Set<String> selectedRightIds = new HashSet<>();
        for (Map.Entry<String, JsonElement> entry : response.entrySet()) {
            String selected = stringValue(entry.getValue());
            if (!leftIds.contains(entry.getKey()) || selected == null || !rightIds.contains(selected)) {
                errors.add("Matching response contains an invalid item.");
            } else if (!selectedRightIds.add(selected)) {
                errors.add("A matching item cannot be selected more than once.");
            }
        }
        if (response.size() > leftIds.size()) {
            errors.add("Matching response contains an unknown left-side item.");
        }
    }

    private static void validateStatementResponse(JsonObject data, JsonObject response,
                                                 String firstAnswer, String secondAnswer,
                                                 List<String> errors) {
        if (!data.has("statements")) {
            String answer = stringValue(response.get("answer"));
            if (!firstAnswer.equalsIgnoreCase(answer) && !secondAnswer.equalsIgnoreCase(answer)) {
                errors.add("Response must be " + firstAnswer + " or " + secondAnswer + ".");
            }
            return;
        }
        JsonObject answers = object(response.get("answers"),
                "Response must contain an answers object.", errors);
        Set<String> statementIds = itemIds(data.get("statements"), "statements", errors);
        if (answers == null) {
            return;
        }
        if (answers.size() == 0) {
            errors.add("Answer at least one statement.");
        }
        for (Map.Entry<String, JsonElement> entry : answers.entrySet()) {
            String value = stringValue(entry.getValue());
            if (!statementIds.contains(entry.getKey())
                    || (!firstAnswer.equalsIgnoreCase(value) && !secondAnswer.equalsIgnoreCase(value))) {
                errors.add("Statement response contains an invalid answer.");
            }
        }
    }

    private static void validateSentenceResponse(JsonElement responseValue,
                                                 JsonElement blanksValue,
                                                 List<String> errors) {
        JsonObject answers = object(responseValue,
                "Response must contain an answers object.", errors);
        JsonArray blanks = array(blanksValue,
                "Question data must contain sentence blanks.", errors);
        if (answers == null || blanks == null) {
            return;
        }
        Set<String> blankIds = new HashSet<>();
        for (JsonElement element : blanks) {
            if (element.isJsonObject()) {
                String id = stringValue(element.getAsJsonObject().get("id"));
                if (id != null) {
                    blankIds.add(id);
                }
            }
        }
        if (answers.size() == 0) {
            errors.add("Answer at least one sentence blank.");
        }
        for (Map.Entry<String, JsonElement> entry : answers.entrySet()) {
            if (!blankIds.contains(entry.getKey()) || !entry.getValue().isJsonPrimitive()
                    || !entry.getValue().getAsJsonPrimitive().isString()) {
                errors.add("Sentence response contains an invalid blank answer.");
            }
        }
    }

    private static void validateDropdownResponse(JsonElement responseValue, JsonElement blanksValue,
                                                List<String> errors) {
        JsonObject selections = object(responseValue,
                "Response must contain a selections object.", errors);
        JsonArray blanks = array(blanksValue, "Question data must contain blanks.", errors);
        if (selections == null || blanks == null) {
            return;
        }
        if (selections.size() == 0) {
            errors.add("Select at least one dropdown answer.");
            return;
        }
        Set<String> blankIds = new HashSet<>();
        for (JsonElement element : blanks) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject blank = element.getAsJsonObject();
            String blankId = stringValue(blank.get("id"));
            if (blankId == null) {
                continue;
            }
            blankIds.add(blankId);
            if (!selections.has(blankId)) {
                continue;
            }
            String selected = stringValue(selections.get(blankId));
            Set<String> choiceIds = new HashSet<>();
            JsonArray choices = array(blank.get("choices"), "Dropdown choices are invalid.", errors);
            if (choices != null) {
                for (JsonElement choice : choices) {
                    if (choice.isJsonObject()) {
                        String choiceId = stringValue(choice.getAsJsonObject().get("id"));
                        if (choiceId != null) {
                            choiceIds.add(choiceId);
                        }
                    }
                }
            }
            if (selected == null || !choiceIds.contains(selected)) {
                errors.add("Dropdown response contains an invalid choice.");
            }
        }
        if (selections.size() > blankIds.size()) {
            errors.add("Dropdown response contains an unknown blank.");
        }
        for (String blankId : selections.keySet()) {
            if (!blankIds.contains(blankId)) {
                errors.add("Dropdown response contains an unknown blank.");
            }
        }
    }

    private static Set<String> itemIds(JsonElement value, String field, List<String> errors) {
        JsonArray items = array(value, "Question data must contain " + field + ".", errors);
        Set<String> ids = new HashSet<>();
        if (items == null) {
            return ids;
        }
        for (JsonElement item : items) {
            if (!item.isJsonObject()) {
                errors.add("Each " + field + " entry must be an object.");
                continue;
            }
            JsonObject object = item.getAsJsonObject();
            String id = stringValue(object.get("id"));
            String text = stringValue(object.get("text"));
            if (id == null || id.trim().isEmpty() || text == null || text.trim().isEmpty()
                    || !ids.add(id)) {
                errors.add(field + " entries require unique ids and non-empty text.");
            }
        }
        return ids;
    }

    private static JsonArray array(JsonElement value, String error, List<String> errors) {
        if (value == null || !value.isJsonArray()) {
            errors.add(error);
            return null;
        }
        return value.getAsJsonArray();
    }

    private static JsonObject object(JsonElement value, String error, List<String> errors) {
        if (value == null || !value.isJsonObject()) {
            errors.add(error);
            return null;
        }
        return value.getAsJsonObject();
    }

    private static boolean containsAnswerField(JsonElement element) {
        if (element == null || element.isJsonNull() || element.isJsonPrimitive()) {
            return false;
        }
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                if (containsAnswerField(child)) {
                    return true;
                }
            }
            return false;
        }
        JsonObject object = element.getAsJsonObject();
        for (String name : object.keySet()) {
            if (ANSWER_FIELDS.contains(name.toLowerCase(java.util.Locale.ROOT))
                    || containsAnswerField(object.get(name))) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsRestrictedQuestionField(JsonElement element) {
        if (element == null || element.isJsonNull() || element.isJsonPrimitive()) {
            return false;
        }
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                if (containsRestrictedQuestionField(child)) {
                    return true;
                }
            }
            return false;
        }
        JsonObject object = element.getAsJsonObject();
        for (String name : object.keySet()) {
            if (QUESTION_GRADING_FIELDS.contains(name.toLowerCase(java.util.Locale.ROOT))
                    || containsRestrictedQuestionField(object.get(name))) {
                return true;
            }
        }
        return false;
    }

    private static void removeStudentRestrictedFields(JsonElement element) {
        if (element == null || element.isJsonNull() || element.isJsonPrimitive()) {
            return;
        }
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                removeStudentRestrictedFields(child);
            }
            return;
        }
        JsonObject object = element.getAsJsonObject();
        for (String name : new HashSet<>(object.keySet())) {
            String normalized = name.toLowerCase(java.util.Locale.ROOT);
            if (QUESTION_GRADING_FIELDS.contains(normalized)
                    || "explanation".equals(normalized)
                    || "importwarnings".equals(normalized)
                    || "_pointssnapshot".equals(normalized)) {
                object.remove(name);
            } else {
                removeStudentRestrictedFields(object.get(name));
            }
        }
    }

    private static Set<String> canonicalStringSet(JsonArray values) {
        if (values == null) {
            return Collections.emptySet();
        }
        Set<String> result = new HashSet<>();
        for (JsonElement element : values) {
            result.add(element.getAsString());
        }
        return result;
    }

    private static String findOptionDisplay(JsonObject data, String optionId) {
        JsonElement options = data.get("options");
        if (options == null || !options.isJsonArray()) {
            return null;
        }
        JsonArray optionList = options.getAsJsonArray();
        for (int i = 0; i < optionList.size(); i++) {
            JsonElement element = optionList.get(i);
            if (element.isJsonObject()) {
                JsonObject option = element.getAsJsonObject();
                if (optionId.equals(stringValue(option.get("id")))) {
                    String text = stringValue(option.get("text"));
                    return text == null ? null : (char) ('A' + i) + ". " + text;
                }
            }
        }
        return null;
    }

    private static String itemText(JsonElement itemsValue, String itemId) {
        if (itemsValue == null || !itemsValue.isJsonArray()) {
            return null;
        }
        for (JsonElement element : itemsValue.getAsJsonArray()) {
            if (element.isJsonObject()) {
                JsonObject item = element.getAsJsonObject();
                if (itemId.equals(stringValue(item.get("id")))) {
                    String text = stringValue(item.get("text"));
                    if (text == null) {
                        text = stringValue(item.get("label"));
                    }
                    return text == null ? stringValue(item.get("prompt")) : text;
                }
            }
        }
        return null;
    }

    private static String choiceText(JsonElement choicesValue, String choiceId) {
        if (choicesValue == null || !choicesValue.isJsonArray()) {
            return null;
        }
        for (JsonElement element : choicesValue.getAsJsonArray()) {
            if (element.isJsonObject()) {
                JsonObject choice = element.getAsJsonObject();
                if (choiceId.equals(stringValue(choice.get("id")))) {
                    String text = stringValue(choice.get("text"));
                    return text == null ? stringValue(choice.get("label")) : text;
                }
            }
        }
        return null;
    }

    private static String requiredString(JsonObject object, String field) {
        String value = stringValue(object.get(field));
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("Missing required field: " + field);
        }
        return value.trim();
    }

    private static String stringValue(JsonElement element) {
        return element == null || !element.isJsonPrimitive()
                ? null : element.getAsString();
    }

    private static String joinErrors(List<String> errors) {
        return String.join(" ", errors);
    }
}
