package com.onlineinternshipin.dao;

import com.onlineinternshipin.model.Project;
import com.onlineinternshipin.model.Student;
import com.onlineinternshipin.utility.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * ProjectDAO - Maps project details directly to 'Projectname' and 'projectdetails'
 * columns in the production 'student' table.
 */
public class ProjectDAO {

    private static final Logger LOGGER = Logger.getLogger(ProjectDAO.class.getName());
    private static final String[] PROJECT_FIELDS = {
            "Projectname", "projectdetails", "pdomain", "technology", "application", "duration",
            "model", "req", "ana", "des", "cod", "test", "cost", "testType", "testDur",
            "knowledge_req", "knowledge_ana", "knowledge_des", "knowledge_cod",
            "knowledge_test", "knowledge_postimpl"
    };

    private final StudentDAO studentDAO = new StudentDAO();

    public List<Project> getProjectsByUserId(int userId) {
        List<Project> list = new ArrayList<>();
        Student s = studentDAO.getStudentById(userId);
        if (s == null) return list;

        String pName = s.getProjectName();
        String pDetails = s.getProjectDetails();

        if ((pName != null && !pName.trim().isEmpty())
                || (pDetails != null && !pDetails.trim().isEmpty())) {
            Project p = new Project();
            p.setProjectId(1);
            p.setUserId(userId);
            p.setProjectName(pName);
            p.setDescription(pDetails != null ? pDetails : "");
            p.setTechnologiesUsed(s.getTechnicalSkill() != null ? s.getTechnicalSkill() : "");
            p.setCreatedAt(new Timestamp(System.currentTimeMillis()));
            list.add(p);
        }
        return list;
    }

    public Project getProjectById(int projectId, int userId) {
        List<Project> list = getProjectsByUserId(userId);
        return list.isEmpty() ? null : list.get(0);
    }

    public boolean addProject(Project p) {
        return createProjectIfNone(p) == SaveResult.SAVED;
    }

    public SaveResult createProjectIfNone(Project p) {
        if (p == null || p.getUserId() <= 0) return SaveResult.STUDENT_NOT_FOUND;
        String columns = "`Projectname`, `projectdetails`, `pdomain`, `technology`, `application`, `duration`, "
                + "`model`, `req`, `ana`, `des`, `cod`, `test`, `cost`, `testType`, `testDur`, `no_issue`, "
                + "`knowledge_req`, `knowledge_ana`, `knowledge_des`, `knowledge_cod`, "
                + "`knowledge_test`, `knowledge_postimpl`";
        String lockSql = "SELECT " + columns + " FROM `student` WHERE `id` = ? FOR UPDATE";
        String updateSql = "UPDATE `student` SET `Projectname` = ?, `projectdetails` = ? WHERE `id` = ?";

        try (Connection connection = DBConnection.getConnection()) {
            connection.setAutoCommit(false);
            try {
                try (PreparedStatement lockStatement = connection.prepareStatement(lockSql)) {
                    lockStatement.setInt(1, p.getUserId());
                    try (ResultSet result = lockStatement.executeQuery()) {
                        if (!result.next()) {
                            connection.rollback();
                            return SaveResult.STUDENT_NOT_FOUND;
                        }
                        if (hasExistingProject(result)) {
                            connection.rollback();
                            return SaveResult.ALREADY_EXISTS;
                        }
                    }
                }

                try (PreparedStatement updateStatement = connection.prepareStatement(updateSql)) {
                    updateStatement.setString(1, p.getProjectName());
                    updateStatement.setString(2, projectDescription(p));
                    updateStatement.setInt(3, p.getUserId());
                    if (updateStatement.executeUpdate() != 1) {
                        connection.rollback();
                        return SaveResult.STUDENT_NOT_FOUND;
                    }
                }
                connection.commit();
                return SaveResult.SAVED;
            } catch (SQLException exception) {
                rollback(connection, exception);
                throw exception;
            }
        } catch (SQLException exception) {
            LOGGER.log(Level.SEVERE, "Unable to save a new project for userId=" + p.getUserId(), exception);
            return SaveResult.FAILED;
        }
    }

    public boolean updateProject(Project p) {
        if (p == null || p.getUserId() <= 0) return false;
        return studentDAO.updateProjects(p.getUserId(), p.getProjectName(), projectDescription(p));
    }

    public boolean deleteProject(int projectId, int userId) {
        return studentDAO.updateProjects(userId, null, null);
    }

    private String projectDescription(Project project) {
        String description = project.getDescription() != null ? project.getDescription() : "";
        if (project.getTechnologiesUsed() != null && !project.getTechnologiesUsed().trim().isEmpty()) {
            description += " [Tech: " + project.getTechnologiesUsed() + "]";
        }
        if (project.getProjectUrl() != null && !project.getProjectUrl().trim().isEmpty()) {
            description += " [URL: " + project.getProjectUrl() + "]";
        }
        return description;
    }

    private boolean hasExistingProject(ResultSet result) throws SQLException {
        for (String field : PROJECT_FIELDS) {
            String value = result.getString(field);
            if (value != null && !value.trim().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private void rollback(Connection connection, SQLException original) {
        try {
            connection.rollback();
        } catch (SQLException rollbackException) {
            original.addSuppressed(rollbackException);
        }
    }

    public enum SaveResult {
        SAVED,
        ALREADY_EXISTS,
        STUDENT_NOT_FOUND,
        FAILED,
        UPDATED
    }
}
