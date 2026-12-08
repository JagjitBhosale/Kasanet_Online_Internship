package com.onlineinternshipin.model;

public enum TestQuestionType {
    SINGLE_MCQ,
    MULTI_MCQ,
    YES_NO,
    TRUE_FALSE,
    MATCH,
    DROPDOWN,
    SENTENCE_COMPLETION,
    IMAGE_BASED;

    public static TestQuestionType fromValue(String value) {
        if (value == null) {
            throw new IllegalArgumentException("Question type is required.");
        }
        try {
            return valueOf(value.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unsupported question type.", ex);
        }
    }
}
