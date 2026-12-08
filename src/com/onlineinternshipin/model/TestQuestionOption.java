package com.onlineinternshipin.model;

public class TestQuestionOption {
    private String optionId;
    private String text;
    private boolean correct;

    public TestQuestionOption() {
    }

    public TestQuestionOption(String optionId, String text, boolean correct) {
        this.optionId = optionId;
        this.text = text;
        this.correct = correct;
    }

    public String getOptionId() {
        return optionId;
    }

    public void setOptionId(String optionId) {
        this.optionId = optionId;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public boolean isCorrect() {
        return correct;
    }

    public void setCorrect(boolean correct) {
        this.correct = correct;
    }
}
