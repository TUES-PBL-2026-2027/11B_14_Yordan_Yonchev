package bg.tues.goalgrid.domain.repository;

import bg.tues.goalgrid.domain.model.LeagueStanding;
import bg.tues.goalgrid.domain.model.ParticipationStatus;
import bg.tues.goalgrid.domain.model.Tournament;
import bg.tues.goalgrid.domain.model.TournamentParticipant;

import java.util.List;
import java.util.Optional;

public interface TournamentRepository {
    Tournament save(Tournament tournament);

    Tournament update(Tournament tournament);

    Optional<Tournament> findById(int tournamentId);

    List<Tournament> findAll();

    boolean deleteById(int tournamentId);

    void saveParticipant(int tournamentId, int teamId, ParticipationStatus status);

    void replaceParticipants(int tournamentId, List<Integer> teamIds);

    void deleteParticipant(int tournamentId, int teamId);

    void updateParticipantStatus(int tournamentId, int teamId, ParticipationStatus status);

    void updateAllParticipantsStatus(int tournamentId, ParticipationStatus status);

    List<TournamentParticipant> findParticipants(int tournamentId);

    List<LeagueStanding> findLeagueStandings(int tournamentId);
}
