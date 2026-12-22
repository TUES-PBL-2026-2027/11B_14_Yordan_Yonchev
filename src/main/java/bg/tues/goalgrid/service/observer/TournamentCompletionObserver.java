package bg.tues.goalgrid.service.observer;

import bg.tues.goalgrid.domain.exception.EntityNotFoundException;
import bg.tues.goalgrid.domain.model.LeagueStanding;
import bg.tues.goalgrid.domain.model.Match;
import bg.tues.goalgrid.domain.model.MatchStage;
import bg.tues.goalgrid.domain.model.MatchStatus;
import bg.tues.goalgrid.domain.model.ParticipationStatus;
import bg.tues.goalgrid.domain.model.Tournament;
import bg.tues.goalgrid.domain.model.TournamentFormat;
import bg.tues.goalgrid.domain.repository.MatchRepository;
import bg.tues.goalgrid.domain.repository.TournamentRepository;

import java.util.List;

public class TournamentCompletionObserver implements MatchResultObserver {
    private final MatchRepository matchRepository;
    private final TournamentRepository tournamentRepository;

    public TournamentCompletionObserver(MatchRepository matchRepository, TournamentRepository tournamentRepository) {
        this.matchRepository = matchRepository;
        this.tournamentRepository = tournamentRepository;
    }

    @Override
    public void onMatchCompleted(Match completedMatch) {
        int tournamentId = completedMatch.getTournamentId();
        Tournament tournament = tournamentRepository.findById(tournamentId)
                .orElseThrow(() -> new EntityNotFoundException("Турнирът не е намерен: " + tournamentId));

        if (tournament.getFormat() == TournamentFormat.KNOCKOUT) {
            if (completedMatch.getStage() == MatchStage.FINAL && completedMatch.getWinnerTeamId() != null) {
                crownChampion(tournament, completedMatch.getWinnerTeamId());
            }
            return;
        }

        // LEAGUE: check if every match in the tournament is FINISHED
        List<Match> allMatches = matchRepository.findByTournament(tournamentId);
        if (allMatches.isEmpty()) {
            return;
        }
        boolean allFinished = allMatches.stream().allMatch(m -> m.getStatus() == MatchStatus.FINISHED);
        if (!allFinished) {
            return;
        }

        List<LeagueStanding> standings = tournamentRepository.findLeagueStandings(tournamentId);
        if (!standings.isEmpty()) {
            int championTeamId = standings.getFirst().teamId();
            crownChampion(tournament, championTeamId);
        }
    }

    private void crownChampion(Tournament tournament, int championTeamId) {
        tournamentRepository.updateParticipantStatus(
                tournament.getTournamentId(),
                championTeamId,
                ParticipationStatus.CHAMPION
        );
        tournament.complete(championTeamId);
        tournamentRepository.update(tournament);
    }
}
