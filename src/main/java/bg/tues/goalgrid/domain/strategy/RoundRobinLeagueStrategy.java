package bg.tues.goalgrid.domain.strategy;

import bg.tues.goalgrid.domain.exception.ValidationException;
import bg.tues.goalgrid.domain.model.Match;
import bg.tues.goalgrid.domain.model.MatchStage;
import bg.tues.goalgrid.domain.model.Team;
import bg.tues.goalgrid.domain.model.TeamSelectionEvaluation;
import bg.tues.goalgrid.domain.model.Tournament;
import bg.tues.goalgrid.domain.model.TournamentFormat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public class RoundRobinLeagueStrategy implements TournamentFormatStrategy {
    public static final int MIN_LEAGUE_TEAMS = 3;
    public static final int POINTS_FOR_WIN = 3;
    public static final int POINTS_FOR_DRAW = 1;
    public static final int POINTS_FOR_LOSS = 0;

    private static final LocalTime DEFAULT_MATCH_TIME = LocalTime.of(17, 0);
    private static final int DAYS_BETWEEN_ROUNDS = 7;

    private final Random random;

    public RoundRobinLeagueStrategy() {
        this(new Random());
    }

    public RoundRobinLeagueStrategy(Random random) {
        this.random = random != null ? random : new Random();
    }

    @Override
    public TournamentFormat getFormat() {
        return TournamentFormat.LEAGUE;
    }

    @Override
    public void validateTeams(int teamCount) {
        if (teamCount < MIN_LEAGUE_TEAMS) {
            throw new ValidationException(
                    "Турнир тип лига изисква поне " + MIN_LEAGUE_TEAMS + " отбора (избрани: " + teamCount + ")."
            );
        }
    }

    @Override
    public TeamSelectionEvaluation evaluateTeamSelection(int teamCount) {
        if (teamCount < 0) {
            throw new ValidationException("Броят на отборите не може да бъде отрицателен.");
        }
        boolean isOdd = teamCount > 0 && teamCount % 2 == 1;
        boolean canConfirm = teamCount >= MIN_LEAGUE_TEAMS;
        return new TeamSelectionEvaluation(teamCount, isOdd, canConfirm, 0, null, List.of());
    }

    @Override
    public List<Match> generateMatches(Tournament tournament, List<Team> teams) {
        validateTeams(teams.size());

        List<Team> rotation = new ArrayList<>(teams);
        Collections.shuffle(rotation, random);

        // Berger circle method: add null sentinel for odd team count (resting team each round)
        if (rotation.size() % 2 == 1) {
            rotation.add(null);
        }

        int n = rotation.size();
        int totalRounds = n - 1;
        int matchesPerRound = n / 2;
        int tournamentId = tournament.getTournamentId() != null ? tournament.getTournamentId() : 0;
        LocalDate startDate = tournament.getStartDate();

        List<Match> matches = new ArrayList<>();

        for (int round = 0; round < totalRounds; round++) {
            int roundNumber = round + 1;
            int position = 1;
            OffsetDateTime roundDate = OffsetDateTime.of(
                    startDate.plusDays((long) round * DAYS_BETWEEN_ROUNDS),
                    DEFAULT_MATCH_TIME,
                    ZoneOffset.UTC
            );

            for (int i = 0; i < matchesPerRound; i++) {
                Team first = rotation.get(i);
                Team second = rotation.get(n - 1 - i);
                if (first == null || second == null) {
                    continue;
                }

                // Alternate home/away balance across rounds and pairs
                boolean swapHomeAway = (round % 2 == 1 && i == 0) || (i % 2 == 1);
                Team home = swapHomeAway ? second : first;
                Team away = swapHomeAway ? first : second;

                matches.add(Match.createScheduled(
                        tournamentId,
                        MatchStage.LEAGUE_ROUND,
                        roundNumber,
                        position++,
                        home.getTeamId(),
                        away.getTeamId(),
                        roundDate.plusHours(position - 2L)
                ));
            }

            // Rotate all positions except index 0
            Team last = rotation.remove(n - 1);
            rotation.add(1, last);
        }

        return matches;
    }

    @Override
    public boolean isDrawAllowed() {
        return true;
    }
}
