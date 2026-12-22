package bg.tues.goalgrid.domain.repository;

import bg.tues.goalgrid.domain.model.Match;

import java.util.List;
import java.util.Optional;

public interface MatchRepository {
    List<Match> saveAll(List<Match> matches);

    Match update(Match match);

    Optional<Match> findById(int matchId);

    List<Match> findByTournament(int tournamentId);
}
