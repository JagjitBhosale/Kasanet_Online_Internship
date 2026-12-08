package com.onlineinternshipin.model;

import java.math.BigDecimal;

public class TestSeries {
    public static final int DEFAULT_QUESTIONS_PER_EXAM = 40;
    public static final int SECONDS_PER_QUESTION = 60;

    private int testSeriesId;
    private String code;
    private String title;
    private String shortName;
    private String description;
    private BigDecimal passingPercentage;
    private boolean published;
    private int questionCount;
    private int questionsPerExam = DEFAULT_QUESTIONS_PER_EXAM;

    public int getTestSeriesId() {
        return testSeriesId;
    }

    public void setTestSeriesId(int testSeriesId) {
        this.testSeriesId = testSeriesId;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getShortName() {
        return shortName;
    }

    public void setShortName(String shortName) {
        this.shortName = shortName;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public BigDecimal getPassingPercentage() {
        return passingPercentage;
    }

    public void setPassingPercentage(BigDecimal passingPercentage) {
        this.passingPercentage = passingPercentage;
    }

    public boolean isPublished() {
        return published;
    }

    public void setPublished(boolean published) {
        this.published = published;
    }

    public int getQuestionCount() {
        return questionCount;
    }

    public void setQuestionCount(int questionCount) {
        this.questionCount = questionCount;
    }

    public boolean isReadyForExam() {
        return published && questionCount >= questionsPerExam;
    }

    public int getQuestionsNeeded() {
        return Math.max(0, questionsPerExam - questionCount);
    }

    public int getQuestionsPerExam() {
        return questionsPerExam;
    }

    public void setQuestionsPerExam(int questionsPerExam) {
        this.questionsPerExam = questionsPerExam;
    }

    public int getDurationSeconds() {
        return Math.multiplyExact(questionsPerExam, SECONDS_PER_QUESTION);
    }
}
