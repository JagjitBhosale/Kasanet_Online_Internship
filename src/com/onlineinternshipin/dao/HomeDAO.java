package com.onlineinternshipin.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import com.onlineinternshipin.utility.DBConnection;

public class HomeDAO {

    public int getEnrolledCourseCount(int studentId) throws SQLException {
        String sql = "SELECT COUNT(DISTINCT course_id) FROM enrollments WHERE user_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, studentId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
                throw new SQLException("Course enrollment count query returned no result.");
            }
        }
    }
}
