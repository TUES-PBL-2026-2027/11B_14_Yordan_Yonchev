package bg.tues.goalgrid.data.postgres;

import bg.tues.goalgrid.domain.exception.EntityNotFoundException;
import bg.tues.goalgrid.domain.exception.GoalGridException;
import bg.tues.goalgrid.domain.model.Match;
import bg.tues.goalgrid.domain.model.MatchSlot;
import bg.tues.goalgrid.domain.model.MatchStage;
import bg.tues.goalgrid.domain.model.MatchStatus;
import bg.tues.goalgrid.domain.repository.MatchRepository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public class PostgresMatchRepository implements MatchRepository {
    private final DatabaseConnectionFactory connectionFactory;

    public PostgresMatchRepository(DatabaseConnectionFactory connectionFactory) {
        this.connectionFactory = connectionFactory;
    }

    @Override
    public List<Match> saveAll(List<Match> matches) {
        if (matches == null || matches.isEmpty()) {
            return List.of();
        }

        // Insert from highest round (FINAL) down to round 1 so next_match_id always exists in DB
        List<Match> orderedForInsert = new ArrayList<>(matches);
        orderedForInsert.sort(Comparator
                .comparingInt(Match::getRoundNumber).reversed()
                .thenComparingInt(Match::getBracketPosition));

        String sql = """
                INSERT INTO matches (
                    tournament_id, stage, round_number, bracket_position,
                    home_team_id, away_team_id, match_date, status,
                    home_score, away_score, penalty_home_score, penalty_away_score,
                    winner_team_id, next_match_id, next_match_slot
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING match_id
                """;

        try (Connection conn = connectionFactory.openConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                for (Match match : orderedForInsert) {
                    match.resolveNextMatchIdFromRef();
                    stmt.setInt(1, match.getTournamentId());
                    stmt.setString(2, match.getStage().name());
                    stmt.setInt(3, match.getRoundNumber());
                    stmt.setInt(4, match.getBracketPosition());
                    setNullableInt(stmt, 5, match.getHomeTeamId());
                    setNullableInt(stmt, 6, match.getAwayTeamId());
                    stmt.setObject(7, match.getMatchDate());
                    stmt.setString(8, match.getStatus().name());
                    setNullableInt(stmt, 9, match.getHomeScore());
                    setNullableInt(stmt, 10, match.getAwayScore());
                    setNullableInt(stmt, 11, match.getPenaltyHomeScore());
                    setNullableInt(stmt, 12, match.getPenaltyAwayScore());
                    setNullableInt(stmt, 13, match.getWinnerTeamId());
                    setNullableInt(stmt, 14, match.getNextMatchId());
                    if (match.getNextMatchSlot() != null) {
                        stmt.setString(15, match.getNextMatchSlot().name());
                    } else {
                        stmt.setNull(15, Types.VARCHAR);
                    }

                    try (ResultSet rs = stmt.executeQuery()) {
                        if (rs.next()) {
                            match.setMatchId(rs.getInt("match_id"));
                        } else {
                            throw new GoalGridException("Неуспешно записване на мач в базата данни.");
                        }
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
            throw new GoalGridException("Грешка при запис на генерираните мачове.", ex);
        }

        List<Match> result = new ArrayList<>(matches);
        result.sort(Comparator
                .comparingInt(Match::getRoundNumber)
                .thenComparingInt(Match::getBracketPosition));
        return result;
    }

    @Override
    public Match update(Match match) {
        String sql = """
                UPDATE matches
                SET home_team_id = ?, away_team_id = ?, status = ?,
                    home_score = ?, away_score = ?,
                    penalty_home_score = ?, penalty_away_score = ?,
                    winner_team_id = ?
                WHERE match_id = ?
                RETURNING match_id, tournament_id, stage, round_number, bracket_position,
                          home_team_id, away_team_id, match_date, status,
                          home_score, away_score, penalty_home_score, penalty_away_score,
                          winner_team_id, next_match_id, next_match_slot
                """;
        try (Connection conn = connectionFactory.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            setNullableInt(stmt, 1, match.getHomeTeamId());
            setNullableInt(stmt, 2, match.getAwayTeamId());
            stmt.setString(3, match.getStatus().name());
            setNullableInt(stmt, 4, match.getHomeScore());
            setNullableInt(stmt, 5, match.getAwayScore());
            setNullableInt(stmt, 6, match.getPenaltyHomeScore());
            setNullableInt(stmt, 7, match.getPenaltyAwayScore());
            setNullableInt(stmt, 8, match.getWinnerTeamId());
            stmt.setInt(9, match.getMatchId());

            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return mapMatch(rs);
                }
                throw new EntityNotFoundException("Мач с ID " + match.getMatchId() + " не е намерен.");
            }
        } catch (SQLException ex) {
            throw new GoalGridException("Грешка при обновяване на мач.", ex);
        }
    }

    @Override
    public Optional<Match> findById(int matchId) {
        String sql = """
                SELECT match_id, tournament_id, stage, round_number, bracket_position,
                       home_team_id, away_team_id, match_date, status,
                       home_score, away_score, penalty_home_score, penalty_away_score,
                       winner_team_id, next_match_id, next_match_slot
                FROM matches
                WHERE match_id = ?
                """;
        try (Connection conn = connectionFactory.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, matchId);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? Optional.of(mapMatch(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new GoalGridException("Грешка при четене на мач.", ex);
        }
    }

    @Override
    public List<Match> findByTournament(int tournamentId) {
        // Reflexive LEFT JOIN aligns with Phase 1 schema verification query
        String sql = """
                SELECT m.match_id, m.tournament_id, m.stage, m.round_number, m.bracket_position,
                       m.home_team_id, m.away_team_id, m.match_date, m.status,
                       m.home_score, m.away_score, m.penalty_home_score, m.penalty_away_score,
                       m.winner_team_id, m.next_match_id, m.next_match_slot
                FROM matches m
                LEFT JOIN matches nm ON nm.match_id = m.next_match_id
                WHERE m.tournament_id = ?
                ORDER BY m.round_number ASC, m.bracket_position ASC
                """;
        List<Match> result = new ArrayList<>();
        try (Connection conn = connectionFactory.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, tournamentId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    result.add(mapMatch(rs));
                }
            }
            return result;
        } catch (SQLException ex) {
            throw new GoalGridException("Грешка при извличане на мачовете на турнира.", ex);
        }
    }

    private void setNullableInt(PreparedStatement stmt, int index, Integer value) throws SQLException {
        if (value != null) {
            stmt.setInt(index, value);
        } else {
            stmt.setNull(index, Types.INTEGER);
        }
    }

    private Match mapMatch(ResultSet rs) throws SQLException {
        String slotStr = rs.getString("next_match_slot");
        return new Match(
                rs.getInt("match_id"),
                rs.getInt("tournament_id"),
                MatchStage.valueOf(rs.getString("stage")),
                rs.getInt("round_number"),
                rs.getInt("bracket_position"),
                rs.getObject("home_team_id", Integer.class),
                rs.getObject("away_team_id", Integer.class),
                rs.getObject("match_date", OffsetDateTime.class),
                MatchStatus.valueOf(rs.getString("status")),
                rs.getObject("home_score", Integer.class),
                rs.getObject("away_score", Integer.class),
                rs.getObject("penalty_home_score", Integer.class),
                rs.getObject("penalty_away_score", Integer.class),
                rs.getObject("winner_team_id", Integer.class),
                rs.getObject("next_match_id", Integer.class),
                slotStr != null ? MatchSlot.valueOf(slotStr) : null
        );
    }
}
