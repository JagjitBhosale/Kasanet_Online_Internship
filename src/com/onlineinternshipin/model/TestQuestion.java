package com.onlineinternshipin.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public class TestQuestion {
    private int questionId;
    private int testSeriesId;
    private String questionType;
    private String questionText;
    private String questionDataJson;
    private String answerKeyJson;
    private BigDecimal points = BigDecimal.ONE;
    private boolean active = true;
    private List<TestQuestionOption> options = new ArrayList<>();
    private List<TestMediaAsset> media = new ArrayList<>();

    public int getQuestionId() {
        return questionId;
    }

    public void setQuestionId(int questionId) {
        this.questionId = questionId;
    }

    public int getTestSeriesId() {
        return testSeriesId;
    }

    public void setTestSeriesId(int testSeriesId) {
        this.testSeriesId = testSeriesId;
    }

    public String getQuestionType() {
        return questionType;
    }

    public void setQuestionType(String questionType) {
        this.questionType = questionType;
    }

    public String getQuestionText() {
        return questionText;
    }

    public void setQuestionText(String questionText) {
        this.questionText = questionText;
    }

    public String getQuestionDataJson() {
        return questionDataJson;
    }

    public void setQuestionDataJson(String questionDataJson) {
        this.questionDataJson = questionDataJson;
    }

    public String getAnswerKeyJson() {
        return answerKeyJson;
    }

    public void setAnswerKeyJson(String answerKeyJson) {
        this.answerKeyJson = answerKeyJson;
    }

    public BigDecimal getPoints() {
        return points;
    }

    public void setPoints(BigDecimal points) {
        this.points = points;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public List<TestQuestionOption> getOptions() {
        return options;
    }

    public void setOptions(List<TestQuestionOption> options) {
        this.options = options == null ? new ArrayList<TestQuestionOption>() : options;
    }

    public List<TestMediaAsset> getMedia() {
        return media;
    }

    public void setMedia(List<TestMediaAsset> media) {
        this.media = media == null ? new ArrayList<TestMediaAsset>() : media;
    }
}
