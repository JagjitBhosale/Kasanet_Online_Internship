package com.onlineinternshipin.model;

import java.math.BigDecimal;
import java.sql.Timestamp;

public class TestAttempt {
    private long attemptId;
    private int studentId;
    private int testSeriesId;
    private String testSeriesTitle;
    private String testSeriesShortName;
    private String studentName;
    private String studentEmail;
    private String collegeName;
    private String studentBranch;
    private int attemptNumber;
    private int seriesAttemptCount;
    private String status;
    private int totalQuestions;
    private int questionsAttempted;
    private int questionsUnanswered;
    private int correctAnswers;
    private int incorrectAnswers;
    private BigDecimal totalMarks;
    private BigDecimal maxMarks;
    private BigDecimal passingPercentage;
    private BigDecimal percentage;
    private String resultStatus;
    private Timestamp startedAt;
    private Timestamp deadlineAt;
    private Timestamp submittedAt;
    private long remainingSeconds;

    public long getAttemptId() {
        return attemptId;
    }

    public void setAttemptId(long attemptId) {
        this.attemptId = attemptId;
    }

    public int getStudentId() {
        return studentId;
    }

    public void setStudentId(int studentId) {
        this.studentId = studentId;
    }

    public int getTestSeriesId() {
        return testSeriesId;
    }

    public void setTestSeriesId(int testSeriesId) {
        this.testSeriesId = testSeriesId;
    }

    public String getTestSeriesTitle() {
        return testSeriesTitle;
    }

    public void setTestSeriesTitle(String testSeriesTitle) {
        this.testSeriesTitle = testSeriesTitle;
    }

    public String getTestSeriesShortName() {
        return testSeriesShortName;
    }

    public void setTestSeriesShortName(String testSeriesShortName) {
        this.testSeriesShortName = testSeriesShortName;
    }

    public String getStudentName() {
        return studentName;
    }

    public void setStudentName(String studentName) {
        this.studentName = studentName;
    }

    public String getStudentEmail() {
        return studentEmail;
    }

    public void setStudentEmail(String studentEmail) {
        this.studentEmail = studentEmail;
    }

    public String getCollegeName() {
        return collegeName;
    }

    public void setCollegeName(String collegeName) {
        this.collegeName = collegeName;
    }

    public String getStudentBranch() {
        return studentBranch;
    }

    public void setStudentBranch(String studentBranch) {
        this.studentBranch = studentBranch;
    }

    public int getAttemptNumber() {
        return attemptNumber;
    }

    public void setAttemptNumber(int attemptNumber) {
        this.attemptNumber = attemptNumber;
    }

    public int getSeriesAttemptCount() {
        return seriesAttemptCount;
    }

    public void setSeriesAttemptCount(int seriesAttemptCount) {
        this.seriesAttemptCount = seriesAttemptCount;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public int getTotalQuestions() {
        return totalQuestions;
    }

    public void setTotalQuestions(int totalQuestions) {
        this.totalQuestions = totalQuestions;
    }

    public int getQuestionsAttempted() {
        return questionsAttempted;
    }

    public void setQuestionsAttempted(int questionsAttempted) {
        this.questionsAttempted = questionsAttempted;
    }

    public int getQuestionsUnanswered() {
        return questionsUnanswered;
    }

    public void setQuestionsUnanswered(int questionsUnanswered) {
        this.questionsUnanswered = questionsUnanswered;
    }

    public int getCorrectAnswers() {
        return correctAnswers;
    }

    public void setCorrectAnswers(int correctAnswers) {
        this.correctAnswers = correctAnswers;
    }

    public int getIncorrectAnswers() {
        return incorrectAnswers;
    }

    public void setIncorrectAnswers(int incorrectAnswers) {
        this.incorrectAnswers = incorrectAnswers;
    }

    public BigDecimal getTotalMarks() {
        return totalMarks;
    }

    public void setTotalMarks(BigDecimal totalMarks) {
        this.totalMarks = totalMarks;
    }

    public BigDecimal getMaxMarks() {
        return maxMarks;
    }

    public void setMaxMarks(BigDecimal maxMarks) {
        this.maxMarks = maxMarks;
    }

    public BigDecimal getPassingPercentage() {
        return passingPercentage;
    }

    public void setPassingPercentage(BigDecimal passingPercentage) {
        this.passingPercentage = passingPercentage;
    }

    public BigDecimal getPercentage() {
        return percentage;
    }

    public void setPercentage(BigDecimal percentage) {
        this.percentage = percentage;
    }

    public String getResultStatus() {
        return resultStatus;
    }

    public void setResultStatus(String resultStatus) {
        this.resultStatus = resultStatus;
    }

    public Timestamp getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(Timestamp startedAt) {
        this.startedAt = startedAt;
    }

    public Timestamp getDeadlineAt() {
        return deadlineAt;
    }

    public void setDeadlineAt(Timestamp deadlineAt) {
        this.deadlineAt = deadlineAt;
    }

    public Timestamp getSubmittedAt() {
        return submittedAt;
    }

    public void setSubmittedAt(Timestamp submittedAt) {
        this.submittedAt = submittedAt;
    }

    public long getRemainingSeconds() {
        return remainingSeconds;
    }

    public void setRemainingSeconds(long remainingSeconds) {
        this.remainingSeconds = Math.max(0, remainingSeconds);
    }

    public boolean isPassed() {
        return "PASS".equalsIgnoreCase(resultStatus);
    }

    public boolean isSubmitted() {
        return "SUBMITTED".equalsIgnoreCase(status) || "TIMED_OUT".equalsIgnoreCase(status);
    }
}
