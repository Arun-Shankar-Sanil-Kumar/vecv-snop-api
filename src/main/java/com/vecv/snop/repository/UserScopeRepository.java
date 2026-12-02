package com.vecv.snop.repository;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class UserScopeRepository {

    private static final String FIND_ACTIVE_PRODUCT_VERTICALS = """
            SELECT DISTINCT scope.dimension_member
            FROM snop.user_scope scope
            JOIN snop.dimension_member member ON member.member_id = scope.dimension_member
                        JOIN snop.user_role user_role ON user_role.app_user = scope.app_user
                                AND user_role.app_role = scope.app_role
                        JOIN snop.app_role role ON role.role_id = scope.app_role
                                AND role.code IN ('CSM', 'ASM')
            WHERE scope.app_user = ?
              AND scope.dimension = 'PRODUCT'
                            AND (scope.workflow IS NULL OR scope.workflow = 'WF-DOMESTIC')
              AND scope.is_active = TRUE
              AND member.level = 'VERTICAL'
              AND member.is_active = TRUE
              AND member.code IN ('LMD', 'HD')
            ORDER BY scope.dimension_member
            """;

    private final JdbcTemplate jdbcTemplate;

    public UserScopeRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<String> findActiveProductVerticals(String userId) {
        return jdbcTemplate.query(FIND_ACTIVE_PRODUCT_VERTICALS,
                (resultSet, rowNumber) -> resultSet.getString("dimension_member"), userId);
    }
}