package bg.tues.goalgrid.data.postgres;

import bg.tues.goalgrid.domain.exception.DuplicateEntityException;
import bg.tues.goalgrid.domain.exception.EntityInUseException;
import bg.tues.goalgrid.domain.exception.EntityNotFoundException;
import bg.tues.goalgrid.domain.exception.GoalGridException;
import bg.tues.goalgrid.domain.model.Team;
import bg.tues.goalgrid.domain.repository.TeamRepository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

public class PostgresTeamRepository implements TeamRepository {
    private static final String SQL_STATE_UNIQUE_VIOLATION = "23505";
    private static final String SQL_STATE_FOREIGN_KEY_VIOLATION = "23503";

    private final DatabaseConnectionFactory connectionFactory;

    public PostgresTeamRepository(DatabaseConnectionFactory connectionFactory) {
        this.connectionFactory = connectionFactory;
    }

    @Override
    public Team save(Team team) {
        String sql = """
                INSERT INTO teams (name, founded_year, emblem_url, coach_name)
                VALUES (?, ?, ?, ?)
                RETURNING team_id, created_at
                """;
        try (Connection conn = connectionFactory.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, team.getName());
            stmt.setInt(2, team.getFoundedYear());
            if (team.getEmblemUrl() != null) {
                stmt.setString(3, team.getEmblemUrl());
            } else {
                stmt.setNull(3, Types.VARCHAR);
            }
            stmt.setString(4, team.getCoachName());

            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return new Team(
                            rs.getInt("team_id"),
                            team.getName(),
                            team.getFoundedYear(),
                            team.getEmblemUrl(),
                            team.getCoachName(),
                            rs.getObject("created_at", OffsetDateTime.class)
                    );
                }
                throw new GoalGridException("Неуспешно записване на отбора в базата данни.");
            }
        } catch (SQLException ex) {
            if (SQL_STATE_UNIQUE_VIOLATION.equals(ex.getSQLState())) {
                throw new DuplicateEntityException("Отбор с име '" + team.getName() + "' вече съществува.", ex);
            }
            throw new GoalGridException("Грешка при запис на отбор.", ex);
        }
    }

    @Override
    public Team update(Team team) {
        String sql = """
                UPDATE teams
                SET name = ?, founded_year = ?, emblem_url = ?, coach_name = ?
                WHERE team_id = ?
                RETURNING team_id, name, founded_year, emblem_url, coach_name, created_at
                """;
        try (Connection conn = connectionFactory.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, team.getName());
            stmt.setInt(2, team.getFoundedYear());
            if (team.getEmblemUrl() != null) {
                stmt.setString(3, team.getEmblemUrl());
            } else {
                stmt.setNull(3, Types.VARCHAR);
            }
            stmt.setString(4, team.getCoachName());
            stmt.setInt(5, team.getTeamId());

            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return mapTeam(rs);
                }
                throw new EntityNotFoundException("Отбор с ID " + team.getTeamId() + " не е намерен.");
            }
        } catch (SQLException ex) {
            if (SQL_STATE_UNIQUE_VIOLATION.equals(ex.getSQLState())) {
                throw new DuplicateEntityException("Отбор с име '" + team.getName() + "' вече съществува.", ex);
            }
            throw new GoalGridException("Грешка при редакция на отбор.", ex);
        }
    }

    @Override
    public Optional<Team> findById(int teamId) {
        String sql = """
                SELECT team_id, name, founded_year, emblem_url, coach_name, created_at
                FROM teams
                WHERE team_id = ?
                """;
        try (Connection conn = connectionFactory.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, teamId);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? Optional.of(mapTeam(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new GoalGridException("Грешка при четене на отбор.", ex);
        }
    }

    @Override
    public Optional<Team> findByName(String name) {
        String sql = """
                SELECT team_id, name, founded_year, emblem_url, coach_name, created_at
                FROM teams
                WHERE name = ?
                """;
        try (Connection conn = connectionFactory.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, name);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? Optional.of(mapTeam(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new GoalGridException("Грешка при търсене на отбор по име.", ex);
        }
    }

    @Override
    public List<Team> findAll() {
        String sql = """
                SELECT team_id, name, founded_year, emblem_url, coach_name, created_at
                FROM teams
                ORDER BY team_id ASC
                """;
        List<Team> result = new ArrayList<>();
        try (Connection conn = connectionFactory.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                result.add(mapTeam(rs));
            }
            return result;
        } catch (SQLException ex) {
            throw new GoalGridException("Грешка при извличане на списъка с отбори.", ex);
        }
    }

    @Override
    public List<Team> findByIds(List<Integer> teamIds) {
        if (teamIds == null || teamIds.isEmpty()) {
            return List.of();
        }
        String placeholders = String.join(",", Collections.nCopies(teamIds.size(), "?"));
        String sql = "SELECT team_id, name, founded_year, emblem_url, coach_name, created_at "
                + "FROM teams WHERE team_id IN (" + placeholders + ") ORDER BY team_id ASC";
        List<Team> result = new ArrayList<>();
        try (Connection conn = connectionFactory.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            for (int i = 0; i < teamIds.size(); i++) {
                stmt.setInt(i + 1, teamIds.get(i));
            }
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    result.add(mapTeam(rs));
                }
            }
            return result;
        } catch (SQLException ex) {
            throw new GoalGridException("Грешка при извличане на избраните отбори.", ex);
        }
    }

    @Override
    public boolean deleteById(int teamId) {
        String sql = "DELETE FROM teams WHERE team_id = ?";
        try (Connection conn = connectionFactory.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, teamId);
            return stmt.executeUpdate() > 0;
        } catch (SQLException ex) {
            if (SQL_STATE_FOREIGN_KEY_VIOLATION.equals(ex.getSQLState())) {
                throw new EntityInUseException("Отборът участва в турнир и не може да бъде изтрит.", ex);
            }
            throw new GoalGridException("Грешка при изтриване на отбор.", ex);
        }
    }

    @Override
    public boolean isTeamUsedInAnyTournament(int teamId) {
        String sql = "SELECT EXISTS (SELECT 1 FROM tournament_teams WHERE team_id = ?)";
        try (Connection conn = connectionFactory.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, teamId);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() && rs.getBoolean(1);
            }
        } catch (SQLException ex) {
            throw new GoalGridException("Грешка при проверка за участие на отбор в турнир.", ex);
        }
    }

    private Team mapTeam(ResultSet rs) throws SQLException {
        return new Team(
                rs.getInt("team_id"),
                rs.getString("name"),
                rs.getInt("founded_year"),
                rs.getString("emblem_url"),
                rs.getString("coach_name"),
                rs.getObject("created_at", OffsetDateTime.class)
        );
    }
}
