package com.onlineinternshipin.utility;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.onlineinternshipin.model.TestQuestionType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public final class TestQuestionFormBuilder {
    private static final Gson GSON = new Gson();
    private static final Pattern ID_PATTERN = Pattern.compile("[A-Za-z0-9_-]{1,40}");

    private TestQuestionFormBuilder() {
        throw new UnsupportedOperationException("TestQuestionFormBuilder is a utility class.");
    }

    public static BuiltQuestion build(String questionType, Map<String, String[]> parameters) {
        TestQuestionType type = TestQuestionType.fromValue(questionType);
        TestQuestionType responseType = type;
        if (type == TestQuestionType.IMAGE_BASED) {
            responseType = TestQuestionType.fromValue(single(parameters, "imageResponseType"));
            if (responseType == TestQuestionType.IMAGE_BASED) {
                throw new IllegalArgumentException("Select a response type for the image-based question.");
            }
        }

        JsonObject data = new JsonObject();
        JsonObject key = new JsonObject();
        if (type == TestQuestionType.IMAGE_BASED) {
            data.addProperty("responseType", responseType.name());
        }
        switch (responseType) {
            case SINGLE_MCQ:
            case MULTI_MCQ:
                buildOptions(parameters, data, key, responseType == TestQuestionType.MULTI_MCQ);
                break;
            case YES_NO:
                buildStatements(parameters, data, key, "YES", "NO");
                break;
            case TRUE_FALSE:
                buildStatements(parameters, data, key, "TRUE", "FALSE");
                break;
            case MATCH:
                buildMatches(parameters, data, key);
                break;
            case DROPDOWN:
                buildDropdowns(parameters, data, key);
                break;
            case SENTENCE_COMPLETION:
                buildSentenceCompletion(parameters, data, key);
                break;
            default:
                throw new IllegalArgumentException("Unsupported question response type.");
        }
        return new BuiltQuestion(GSON.toJson(data), GSON.toJson(key));
    }

    private static void buildOptions(Map<String, String[]> parameters, JsonObject data,
                                     JsonObject key, boolean multiple) {
        List<String> ids = values(parameters, "optionId");
        List<String> texts = values(parameters, "optionText");
        requireSameCount(ids, texts, "Every answer option requires an id and text.");
        JsonArray options = new JsonArray();
        List<String> correctOptionIds = values(parameters, "correctOptionId");
        for (int i = 0; i < ids.size(); i++) {
            if (!multiple && i == 4 && texts.get(i).isEmpty()) {
                if (correctOptionIds.contains(ids.get(i))) {
                    throw new IllegalArgumentException("The optional fifth option needs text before it can be selected.");
                }
                continue;
            }
            JsonObject option = new JsonObject();
            option.addProperty("id", requiredId(ids.get(i), "Option"));
            option.addProperty("text", requiredText(texts.get(i), "Option text"));
            options.add(option);
        }
        JsonArray correct = new JsonArray();
        for (String id : correctOptionIds) {
            correct.add(requiredId(id, "Correct option"));
        }
        data.add("options", options);
        key.add("correctOptionIds", correct);
        if (!multiple && correct.size() > 1) {
            throw new IllegalArgumentException("Single-answer MCQs accept only one correct answer.");
        }
    }

    private static void buildStatements(Map<String, String[]> parameters, JsonObject data,
                                        JsonObject key, String firstAnswer, String secondAnswer) {
        List<String> ids = values(parameters, "statementId");
        List<String> texts = values(parameters, "statementText");
        List<String> answers = values(parameters, "statementAnswer");
        requireSameCount(ids, texts, "Every statement requires text.");
        requireSameCount(ids, answers, "Select an answer for every statement.");
        JsonArray statements = new JsonArray();
        JsonObject answerMap = new JsonObject();
        for (int i = 0; i < ids.size(); i++) {
            String id = requiredId(ids.get(i), "Statement");
            String answer = requiredText(answers.get(i), "Statement answer").toUpperCase(java.util.Locale.ROOT);
            if (!firstAnswer.equals(answer) && !secondAnswer.equals(answer)) {
                throw new IllegalArgumentException("Select a valid answer for each statement.");
            }
            JsonObject statement = new JsonObject();
            statement.addProperty("id", id);
            statement.addProperty("text", requiredText(texts.get(i), "Statement text"));
            statements.add(statement);
            answerMap.addProperty(id, answer);
        }
        data.add("statements", statements);
        key.add("answers", answerMap);
    }

    private static void buildMatches(Map<String, String[]> parameters, JsonObject data,
                                     JsonObject key) {
        List<String> leftIds = values(parameters, "leftId");
        List<String> leftTexts = values(parameters, "leftText");
        List<String> rightIds = values(parameters, "rightId");
        List<String> rightTexts = values(parameters, "rightText");
        requireSameCount(leftIds, leftTexts, "Every left item requires text.");
        requireSameCount(rightIds, rightTexts, "Every right item requires text.");
        JsonArray leftItems = buildItems(leftIds, leftTexts, "Left item");
        JsonArray rightItems = buildItems(rightIds, rightTexts, "Right item");
        JsonObject matches = new JsonObject();
        for (String rawId : leftIds) {
            String id = requiredId(rawId, "Left item");
            matches.addProperty(id, requiredId(single(parameters, "match_" + id), "Matching answer"));
        }
        data.add("leftItems", leftItems);
        data.add("rightItems", rightItems);
        key.add("matches", matches);
    }

    private static void buildDropdowns(Map<String, String[]> parameters, JsonObject data,
                                       JsonObject key) {
        List<String> blankIds = values(parameters, "blankId");
        List<String> prompts = values(parameters, "blankPrompt");
        requireSameCount(blankIds, prompts, "Every dropdown blank requires a prompt.");
        JsonArray blanks = new JsonArray();
        JsonObject selections = new JsonObject();
        for (int i = 0; i < blankIds.size(); i++) {
            String blankId = requiredId(blankIds.get(i), "Dropdown blank");
            JsonObject blank = new JsonObject();
            blank.addProperty("id", blankId);
            blank.addProperty("prompt", requiredText(prompts.get(i), "Dropdown prompt"));
            List<String> choiceIds = values(parameters, "choiceId_" + blankId);
            List<String> choiceTexts = values(parameters, "choiceText_" + blankId);
            requireSameCount(choiceIds, choiceTexts, "Every dropdown choice requires text.");
            blank.add("choices", buildItems(choiceIds, choiceTexts, "Dropdown choice"));
            blanks.add(blank);
            selections.addProperty(blankId,
                    requiredId(single(parameters, "dropdownCorrect_" + blankId), "Correct dropdown choice"));
        }
        data.add("blanks", blanks);
        key.add("selections", selections);
    }

    private static void buildSentenceCompletion(Map<String, String[]> parameters,
                                                JsonObject data, JsonObject key) {
        List<String> blankIds = values(parameters, "sentenceBlankId");
        List<String> prompts = values(parameters, "sentenceBlankPrompt");
        requireSameCount(blankIds, prompts, "Every sentence blank requires a prompt.");
        JsonArray blanks = new JsonArray();
        JsonObject acceptedAnswers = new JsonObject();
        for (int i = 0; i < blankIds.size(); i++) {
            String blankId = requiredId(blankIds.get(i), "Sentence blank");
            JsonObject blank = new JsonObject();
            blank.addProperty("id", blankId);
            blank.addProperty("prompt", requiredText(prompts.get(i), "Sentence blank prompt"));
            blanks.add(blank);
            JsonArray accepted = new JsonArray();
            for (String answer : values(parameters, "acceptedAnswer_" + blankId)) {
                accepted.add(requiredText(answer, "Accepted answer"));
            }
            acceptedAnswers.add(blankId, accepted);
        }
        data.add("blanks", blanks);
        data.addProperty("caseSensitive", optionalBoolean(parameters, "caseSensitive", false));
        data.addProperty("ignorePunctuation", optionalBoolean(parameters, "ignorePunctuation", false));
        data.addProperty("normalizeWhitespace", optionalBoolean(parameters, "normalizeWhitespace", true));
        key.add("acceptedAnswers", acceptedAnswers);
    }

    private static JsonArray buildItems(List<String> ids, List<String> texts, String label) {
        JsonArray items = new JsonArray();
        for (int i = 0; i < ids.size(); i++) {
            JsonObject item = new JsonObject();
            item.addProperty("id", requiredId(ids.get(i), label));
            item.addProperty("text", requiredText(texts.get(i), label + " text"));
            items.add(item);
        }
        return items;
    }

    private static List<String> values(Map<String, String[]> parameters, String name) {
        String[] supplied = parameters == null ? null : parameters.get(name);
        List<String> values = new ArrayList<>();
        if (supplied != null) {
            for (String value : supplied) {
                values.add(value == null ? "" : value.trim());
            }
        }
        return values;
    }

    private static String single(Map<String, String[]> parameters, String name) {
        List<String> values = values(parameters, name);
        if (values.size() != 1 || values.get(0).isEmpty()) {
            throw new IllegalArgumentException(name + " is required.");
        }
        return values.get(0);
    }

    private static boolean optionalBoolean(Map<String, String[]> parameters,
                                           String name, boolean defaultValue) {
        List<String> values = values(parameters, name);
        if (values.isEmpty()) {
            return defaultValue;
        }
        if (values.size() != 1) {
            throw new IllegalArgumentException(name + " is invalid.");
        }
        if ("true".equalsIgnoreCase(values.get(0))) {
            return true;
        }
        if ("false".equalsIgnoreCase(values.get(0))) {
            return false;
        }
        throw new IllegalArgumentException(name + " is invalid.");
    }

    private static void requireSameCount(List<String> first, List<String> second, String message) {
        if (first.isEmpty() || first.size() != second.size()) {
            throw new IllegalArgumentException(message);
        }
    }

    private static String requiredId(String value, String label) {
        String id = requiredText(value, label + " id");
        if (!ID_PATTERN.matcher(id).matches()) {
            throw new IllegalArgumentException(label + " id is invalid.");
        }
        return id;
    }

    private static String requiredText(String value, String label) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(label + " is required.");
        }
        return value.trim();
    }

    public static final class BuiltQuestion {
        private final String questionDataJson;
        private final String answerKeyJson;

        private BuiltQuestion(String questionDataJson, String answerKeyJson) {
            this.questionDataJson = questionDataJson;
            this.answerKeyJson = answerKeyJson;
        }

        public String getQuestionDataJson() {
            return questionDataJson;
        }

        public String getAnswerKeyJson() {
            return answerKeyJson;
        }
    }
}
