package bg.tues.goalgrid.data.postgres;

import bg.tues.goalgrid.domain.exception.EntityNotFoundException;
import bg.tues.goalgrid.domain.exception.GoalGridException;
import bg.tues.goalgrid.domain.model.LeagueStanding;
import bg.tues.goalgrid.domain.model.ParticipationStatus;
import bg.tues.goalgrid.domain.model.Tournament;
import bg.tues.goalgrid.domain.model.TournamentFormat;
import bg.tues.goalgrid.domain.model.TournamentParticipant;
import bg.tues.goalgrid.domain.model.TournamentStatus;
import bg.tues.goalgrid.domain.repository.TournamentRepository;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class PostgresTournamentRepository implements TournamentRepository {
    private final DatabaseConnectionFactory connectionFactory;

    public PostgresTournamentRepository(DatabaseConnectionFactory connectionFactory) {
        this.connectionFactory = connectionFactory;
    }

    @Override
    public Tournament save(Tournament tournament) {
        String sql = """
                INSERT INTO tournaments (name, format, status, start_date, winner_team_id)
                VALUES (?, ?, ?, ?, ?)
                RETURNING tournament_id, created_at
                """;
        try (Connection conn = connectionFactory.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, tournament.getName());
            stmt.setString(2, tournament.getFormat().name());
            stmt.setString(3, tournament.getStatus().name());
            stmt.setDate(4, Date.valueOf(tournament.getStartDate()));
            if (tournament.getWinnerTeamId() != null) {
                stmt.setInt(5, tournament.getWinnerTeamId());
            } else {
                stmt.setNull(5, Types.INTEGER);
            }

            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return new Tournament(
                            rs.getInt("tournament_id"),
                            tournament.getName(),
                            tournament.getFormat(),
                            tournament.getStatus(),
                            tournament.getStartDate(),
                            tournament.getWinnerTeamId(),
                            rs.getObject("created_at", OffsetDateTime.class)
                    );
                }
                throw new GoalGridException("Неуспешно записване на турнира.");
            }
        } catch (SQLException ex) {
            throw new GoalGridException("Грешка при запис на турнир.", ex);
        }
    }

    @Override
    public Tournament update(Tournament tournament) {
        String sql = """
                UPDATE tournaments
                SET name = ?, status = ?, winner_team_id = ?
                WHERE tournament_id = ?
                RETURNING tournament_id, name, format, status, start_date, winner_team_id, created_at
                """;
        try (Connection conn = connectionFactory.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, tournament.getName());
            stmt.setString(2, tournament.getStatus().name());
            if (tournament.getWinnerTeamId() != null) {
                stmt.setInt(3, tournament.getWinnerTeamId());
            } else {
                stmt.setNull(3, Types.INTEGER);
            }
            stmt.setInt(4, tournament.getTournamentId());

            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return mapTournament(rs);
                }
                throw new EntityNotFoundException("Турнир с ID " + tournament.getTournamentId() + " не е намерен.");
            }
        } catch (SQLException ex) {
            throw new GoalGridException("Грешка при обновяване на турнир.", ex);
        }
    }

    @Override
    public Optional<Tournament> findById(int tournamentId) {
        String sql = """
                SELECT tournament_id, name, format, status, start_date, winner_team_id, created_at
                FROM tournaments
                WHERE tournament_id = ?
                """;
        try (Connection conn = connectionFactory.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, tournamentId);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? Optional.of(mapTournament(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new GoalGridException("Грешка при четене на турнир.", ex);
        }
    }

    @Override
    public List<Tournament> findAll() {
        String sql = """
                SELECT tournament_id, name, format, status, start_date, winner_team_id, created_at
                FROM tournaments
                ORDER BY tournament_id DESC
                """;
        List<Tournament> result = new ArrayList<>();
        try (Connection conn = connectionFactory.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                result.add(mapTournament(rs));
            }
            return result;
        } catch (SQLException ex) {
            throw new GoalGridException("Грешка при извличане на списъка с турнири.", ex);
        }
    }

    @Override
    public boolean deleteById(int tournamentId) {
        String sql = "DELETE FROM tournaments WHERE tournament_id = ?";
        try (Connection conn = connectionFactory.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, tournamentId);
            return stmt.executeUpdate() > 0;
        } catch (SQLException ex) {
            throw new GoalGridException("Грешка при изтриване на турнир.", ex);
        }
    }

    @Override
    public void saveParticipant(int tournamentId, int teamId, ParticipationStatus status) {
        String sql = """
                INSERT INTO tournament_teams (tournament_id, team_id, participation_status)
                VALUES (?, ?, ?)
                """;
        try (Connection conn = connectionFactory.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, tournamentId);
            stmt.setInt(2, teamId);
            stmt.setString(3, status.name());
            stmt.executeUpdate();
        } catch (SQLException ex) {
            throw new GoalGridException("Грешка при добавяне на отбор в турнир.", ex);
        }
    }

    @Override
    public void replaceParticipants(int tournamentId, List<Integer> teamIds) {
        String deleteSql = "DELETE FROM tournament_teams WHERE tournament_id = ?";
        String insertSql = """
                INSERT INTO tournament_teams (tournament_id, team_id, participation_status)
                VALUES (?, ?, ?)
                """;
        try (Connection conn = connectionFactory.openConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement deleteStmt = conn.prepareStatement(deleteSql)) {
                    deleteStmt.setInt(1, tournamentId);
                    deleteStmt.executeUpdate();
                }

                if (!teamIds.isEmpty()) {
                    try (PreparedStatement insertStmt = conn.prepareStatement(insertSql)) {
                        for (Integer teamId : teamIds) {
                            insertStmt.setInt(1, tournamentId);
                            insertStmt.setInt(2, teamId);
                            insertStmt.setString(3, ParticipationStatus.REGISTERED.name());
                            insertStmt.addBatch();
                        }
                        insertStmt.executeBatch();
                    }
                }
                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException ex) {
            throw new GoalGridException("Грешка при обновяване на участниците в турнира.", ex);
        }
    }

    @Override
    public void deleteParticipant(int tournamentId, int teamId) {
        String sql = "DELETE FROM tournament_teams WHERE tournament_id = ? AND team_id = ?";
        try (Connection conn = connectionFactory.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, tournamentId);
            stmt.setInt(2, teamId);
            stmt.executeUpdate();
        } catch (SQLException ex) {
            throw new GoalGridException("Грешка при премахване на отбор от турнир.", ex);
        }
    }

    @Override
    public void updateParticipantStatus(int tournamentId, int teamId, ParticipationStatus status) {
        String sql = """
                UPDATE tournament_teams
                SET participation_status = ?
                WHERE tournament_id = ? AND team_id = ?
                """;
        try (Connection conn = connectionFactory.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, status.name());
            stmt.setInt(2, tournamentId);
            stmt.setInt(3, teamId);
            stmt.executeUpdate();
        } catch (SQLException ex) {
            throw new GoalGridException("Грешка при обновяване на статуса на отбор в турнир.", ex);
        }
    }

    @Override
    public void updateAllParticipantsStatus(int tournamentId, ParticipationStatus status) {
        String sql = """
                UPDATE tournament_teams
                SET participation_status = ?
                WHERE tournament_id = ?
                """;
        try (Connection conn = connectionFactory.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, status.name());
            stmt.setInt(2, tournamentId);
            stmt.executeUpdate();
        } catch (SQLException ex) {
            throw new GoalGridException("Грешка при масово обновяване на статусите в турнир.", ex);
        }
    }

    @Override
    public List<TournamentParticipant> findParticipants(int tournamentId) {
        String sql = """
                SELECT tournament_id, team_id, participation_status
                FROM tournament_teams
                WHERE tournament_id = ?
                ORDER BY team_id ASC
                """;
        List<TournamentParticipant> result = new ArrayList<>();
        try (Connection conn = connectionFactory.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, tournamentId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    result.add(new TournamentParticipant(
                            rs.getInt("tournament_id"),
                            rs.getInt("team_id"),
                            ParticipationStatus.valueOf(rs.getString("participation_status"))
                    ));
                }
            }
            return result;
        } catch (SQLException ex) {
            throw new GoalGridException("Грешка при извличане на участниците в турнир.", ex);
        }
    }

    @Override
    public List<LeagueStanding> findLeagueStandings(int tournamentId) {
        String sql = """
                SELECT tournament_id, team_id, team_name, played, wins, draws, losses,
                       goals_for, goals_against, goal_diff, points, position
                FROM league_standings
                WHERE tournament_id = ?
                ORDER BY position ASC, team_name ASC
                """;
        List<LeagueStanding> result = new ArrayList<>();
        try (Connection conn = connectionFactory.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, tournamentId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    result.add(new LeagueStanding(
                            rs.getInt("tournament_id"),
                            rs.getInt("team_id"),
                            rs.getString("team_name"),
                            rs.getInt("played"),
                            rs.getInt("wins"),
                            rs.getInt("draws"),
                            rs.getInt("losses"),
                            rs.getInt("goals_for"),
                            rs.getInt("goals_against"),
                            rs.getInt("goal_diff"),
                            rs.getInt("points"),
                            rs.getInt("position")
                    ));
                }
            }
            return result;
        } catch (SQLException ex) {
            throw new GoalGridException("Грешка при извличане на класирането на лигата.", ex);
        }
    }

    private Tournament mapTournament(ResultSet rs) throws SQLException {
        Integer winnerId = rs.getObject("winner_team_id", Integer.class);
        return new Tournament(
                rs.getInt("tournament_id"),
                rs.getString("name"),
                TournamentFormat.valueOf(rs.getString("format")),
                TournamentStatus.valueOf(rs.getString("status")),
                rs.getDate("start_date").toLocalDate(),
                winnerId,
                rs.getObject("created_at", OffsetDateTime.class)
        );
    }
}
