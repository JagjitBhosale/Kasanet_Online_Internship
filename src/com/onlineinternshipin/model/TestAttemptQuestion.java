package com.onlineinternshipin.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public class TestAttemptQuestion {
    private long attemptQuestionId;
    private int questionOrder;
    private String questionType;
    private String questionText;
    private String questionDataJson;
    private String responseJson;
    private boolean answered;
    private boolean markedForReview;
    private Boolean correct;
    private BigDecimal earnedMarks;
    private String answerDisplay;
    private String correctAnswerDisplay;
    private List<String> answerDisplayItems = new ArrayList<>();
    private List<String> correctAnswerDisplayItems = new ArrayList<>();
    private List<TestMediaAsset> media = new ArrayList<>();

    public long getAttemptQuestionId() {
        return attemptQuestionId;
    }

    public void setAttemptQuestionId(long attemptQuestionId) {
        this.attemptQuestionId = attemptQuestionId;
    }

    public int getQuestionOrder() {
        return questionOrder;
    }

    public void setQuestionOrder(int questionOrder) {
        this.questionOrder = questionOrder;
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

    public String getResponseJson() {
        return responseJson;
    }

    public void setResponseJson(String responseJson) {
        this.responseJson = responseJson;
        this.answered = responseJson != null && !responseJson.trim().isEmpty();
    }

    public boolean isAnswered() {
        return answered;
    }

    public void setAnswered(boolean answered) {
        this.answered = answered;
    }

    public boolean isMarkedForReview() {
        return markedForReview;
    }

    public void setMarkedForReview(boolean markedForReview) {
        this.markedForReview = markedForReview;
    }

    public Boolean getCorrect() {
        return correct;
    }

    public void setCorrect(Boolean correct) {
        this.correct = correct;
    }

    public BigDecimal getEarnedMarks() {
        return earnedMarks;
    }

    public void setEarnedMarks(BigDecimal earnedMarks) {
        this.earnedMarks = earnedMarks;
    }

    public String getAnswerDisplay() {
        return answerDisplay;
    }

    public void setAnswerDisplay(String answerDisplay) {
        this.answerDisplay = answerDisplay;
    }

    public String getCorrectAnswerDisplay() {
        return correctAnswerDisplay;
    }

    public void setCorrectAnswerDisplay(String correctAnswerDisplay) {
        this.correctAnswerDisplay = correctAnswerDisplay;
    }

    public List<String> getAnswerDisplayItems() {
        return answerDisplayItems;
    }

    public void setAnswerDisplayItems(List<String> answerDisplayItems) {
        this.answerDisplayItems = answerDisplayItems == null
                ? new ArrayList<String>() : answerDisplayItems;
    }

    public List<String> getCorrectAnswerDisplayItems() {
        return correctAnswerDisplayItems;
    }

    public void setCorrectAnswerDisplayItems(List<String> correctAnswerDisplayItems) {
        this.correctAnswerDisplayItems = correctAnswerDisplayItems == null
                ? new ArrayList<String>() : correctAnswerDisplayItems;
    }

    public List<TestMediaAsset> getMedia() {
        return media;
    }

    public void setMedia(List<TestMediaAsset> media) {
        this.media = media == null ? new ArrayList<TestMediaAsset>() : media;
    }
}
