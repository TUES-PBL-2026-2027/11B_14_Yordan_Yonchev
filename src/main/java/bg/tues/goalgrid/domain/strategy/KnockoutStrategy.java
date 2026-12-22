package bg.tues.goalgrid.domain.strategy;

import bg.tues.goalgrid.domain.exception.ValidationException;
import bg.tues.goalgrid.domain.model.Match;
import bg.tues.goalgrid.domain.model.MatchSlot;
import bg.tues.goalgrid.domain.model.MatchStage;
import bg.tues.goalgrid.domain.model.SelectionWarning;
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
import java.util.Comparator;
import java.util.List;
import java.util.Random;

public class KnockoutStrategy implements TournamentFormatStrategy {
    public static final int MIN_KNOCKOUT_TEAMS = 2;
    public static final int MAX_KNOCKOUT_TEAMS = 16;
    public static final String WARNING_CODE_ODD_BYE = "ODD_TEAM_COUNT_BYE";
    public static final String WARNING_CODE_NON_POWER_OF_TWO_BYE = "NON_POWER_OF_TWO_BYE";
    public static final String SEVERITY_WARNING = "WARNING";

    private static final LocalTime DEFAULT_MATCH_TIME = LocalTime.of(18, 0);
    private static final int DAYS_BETWEEN_ROUNDS = 3;

    private final Random random;

    public KnockoutStrategy() {
        this(new Random());
    }

    public KnockoutStrategy(Random random) {
        this.random = random != null ? random : new Random();
    }

    @Override
    public TournamentFormat getFormat() {
        return TournamentFormat.KNOCKOUT;
    }

    @Override
    public void validateTeams(int teamCount) {
        if (teamCount < MIN_KNOCKOUT_TEAMS || teamCount > MAX_KNOCKOUT_TEAMS) {
            throw new ValidationException(
                    "Елиминационният турнир изисква между " + MIN_KNOCKOUT_TEAMS
                            + " и " + MAX_KNOCKOUT_TEAMS + " отбора (избрани: " + teamCount + ")."
            );
        }
    }

    @Override
    public TeamSelectionEvaluation evaluateTeamSelection(int teamCount) {
        if (teamCount < 0) {
            throw new ValidationException("Броят на отборите не може да бъде отрицателен.");
        }

        boolean isOdd = teamCount > 0 && teamCount % 2 == 1;
        if (teamCount < MIN_KNOCKOUT_TEAMS || teamCount > MAX_KNOCKOUT_TEAMS) {
            return new TeamSelectionEvaluation(teamCount, isOdd, false, 0, null, List.of());
        }

        int targetBracketSize = nextPowerOfTwo(teamCount);
        int byeCount = targetBracketSize - teamCount;
        List<SelectionWarning> warnings = new ArrayList<>();

        if (isOdd) {
            String message = buildOddTeamWarningMessage(teamCount, byeCount, targetBracketSize);
            warnings.add(new SelectionWarning(WARNING_CODE_ODD_BYE, SEVERITY_WARNING, message, byeCount));
        } else if (byeCount > 0) {
            String message = String.format(
                    "Избрани са %d отбора (не е степен на 2). Ако турнирът бъде потвърден така, %d отбора ще бъдат "
                            + "поставени директно в следващия кръг (служебно класиране / bye), за да се запълни "
                            + "схема от %d отбора.",
                    teamCount, byeCount, targetBracketSize
            );
            warnings.add(new SelectionWarning(WARNING_CODE_NON_POWER_OF_TWO_BYE, SEVERITY_WARNING, message, byeCount));
        }

        return new TeamSelectionEvaluation(teamCount, isOdd, true, byeCount, targetBracketSize, warnings);
    }

    @Override
    public List<Match> generateMatches(Tournament tournament, List<Team> teams) {
        validateTeams(teams.size());

        List<Team> shuffled = new ArrayList<>(teams);
        Collections.shuffle(shuffled, random);

        int teamCount = shuffled.size();
        int bracketSize = nextPowerOfTwo(teamCount);
        int totalRounds = Integer.numberOfTrailingZeros(bracketSize);
        int tournamentId = tournament.getTournamentId() != null ? tournament.getTournamentId() : 0;
        LocalDate startDate = tournament.getStartDate();

        List<Match> allMatches = new ArrayList<>();

        if (teamCount == bracketSize) {
            List<List<Match>> rounds = buildFullTreeRounds(tournamentId, startDate, totalRounds, 1, allMatches);
            List<Match> round1 = rounds.getFirst();
            for (int i = 0; i < round1.size(); i++) {
                Match match = round1.get(i);
                match.assignTeamToSlot(shuffled.get(2 * i).getTeamId(), MatchSlot.HOME);
                match.assignTeamToSlot(shuffled.get(2 * i + 1).getTeamId(), MatchSlot.AWAY);
            }
            return allMatches;
        }

        // Build rounds 2..totalRounds as a full binary tree
        List<List<Match>> upperRounds = buildFullTreeRounds(tournamentId, startDate, totalRounds, 2, allMatches);
        List<Match> round2 = upperRounds.getFirst();

        // Balance incoming Round 2 slots: all HOME slots first, then all AWAY slots
        List<IncomingSlot> balancedSlots = new ArrayList<>(bracketSize / 2);
        for (Match match : round2) {
            balancedSlots.add(new IncomingSlot(match, MatchSlot.HOME));
        }
        for (Match match : round2) {
            balancedSlots.add(new IncomingSlot(match, MatchSlot.AWAY));
        }

        int round1MatchCount = teamCount - (bracketSize / 2);
        int byeCount = bracketSize - teamCount;

        List<IncomingSlot> feederSlots = new ArrayList<>(balancedSlots.subList(0, round1MatchCount));
        feederSlots.sort(Comparator
                .comparingInt((IncomingSlot s) -> s.targetMatch().getBracketPosition())
                .thenComparingInt(s -> s.slot() == MatchSlot.HOME ? 0 : 1));

        List<IncomingSlot> byeSlots = balancedSlots.subList(round1MatchCount, round1MatchCount + byeCount);

        MatchStage round1Stage = stageForRoundsRemaining(totalRounds - 1);
        OffsetDateTime round1Date = dateForRound(startDate, 1);

        int teamCursor = 0;
        for (int i = 0; i < round1MatchCount; i++) {
            IncomingSlot feeder = feederSlots.get(i);
            int homeTeamId = shuffled.get(teamCursor++).getTeamId();
            int awayTeamId = shuffled.get(teamCursor++).getTeamId();
            Match match = Match.createScheduled(
                    tournamentId,
                    round1Stage,
                    1,
                    i + 1,
                    homeTeamId,
                    awayTeamId,
                    round1Date.plusHours(i)
            );
            match.linkNextMatch(feeder.targetMatch(), feeder.slot());
            allMatches.add(match);
        }

        for (IncomingSlot byeSlot : byeSlots) {
            int byeTeamId = shuffled.get(teamCursor++).getTeamId();
            byeSlot.targetMatch().assignTeamToSlot(byeTeamId, byeSlot.slot());
        }

        allMatches.sort(Comparator
                .comparingInt(Match::getRoundNumber)
                .thenComparingInt(Match::getBracketPosition));

        return allMatches;
    }

    @Override
    public boolean isDrawAllowed() {
        return false;
    }

    public static int nextPowerOfTwo(int n) {
        int power = 1;
        while (power < n) {
            power <<= 1;
        }
        return power;
    }

    private List<List<Match>> buildFullTreeRounds(
            int tournamentId,
            LocalDate startDate,
            int totalRounds,
            int startRoundNumber,
            List<Match> allMatches
    ) {
        List<List<Match>> rounds = new ArrayList<>();
        int bracketSize = 1 << totalRounds;

        for (int roundNumber = startRoundNumber; roundNumber <= totalRounds; roundNumber++) {
            int roundsRemaining = totalRounds - roundNumber;
            int matchesInRound = bracketSize / (1 << roundNumber);
            MatchStage stage = stageForRoundsRemaining(roundsRemaining);
            OffsetDateTime roundDate = dateForRound(startDate, roundNumber);

            List<Match> currentRound = new ArrayList<>(matchesInRound);
            for (int pos = 1; pos <= matchesInRound; pos++) {
                Match match = Match.createPendingSlot(
                        tournamentId,
                        stage,
                        roundNumber,
                        pos,
                        roundDate.plusHours(pos - 1L)
                );
                currentRound.add(match);
                allMatches.add(match);
            }
            rounds.add(currentRound);
        }

        for (int i = 0; i < rounds.size() - 1; i++) {
            List<Match> current = rounds.get(i);
            List<Match> next = rounds.get(i + 1);
            for (int j = 0; j < current.size(); j++) {
                Match target = next.get(j / 2);
                MatchSlot slot = (j % 2 == 0) ? MatchSlot.HOME : MatchSlot.AWAY;
                current.get(j).linkNextMatch(target, slot);
            }
        }

        return rounds;
    }

    private MatchStage stageForRoundsRemaining(int roundsRemaining) {
        return switch (roundsRemaining) {
            case 0 -> MatchStage.FINAL;
            case 1 -> MatchStage.SEMI_FINAL;
            case 2 -> MatchStage.QUARTER_FINAL;
            case 3 -> MatchStage.ROUND_OF_16;
            default -> throw new ValidationException("Неподдържан брой кръгове за елиминационен турнир.");
        };
    }

    private OffsetDateTime dateForRound(LocalDate startDate, int roundNumber) {
        return OffsetDateTime.of(
                startDate.plusDays((long) (roundNumber - 1) * DAYS_BETWEEN_ROUNDS),
                DEFAULT_MATCH_TIME,
                ZoneOffset.UTC
        );
    }

    private String buildOddTeamWarningMessage(int teamCount, int byeCount, int targetBracketSize) {
        if (byeCount == 1) {
            return String.format(
                    "Избран е нечетен брой отбори (%d). Ако турнирът бъде оставен и потвърден така, 1 отбор ще бъде "
                            + "поставен директно в следващия кръг (Пример: победителят от Отбор 1 срещу Отбор 2 "
                            + "играе директно срещу Отбор 3).",
                    teamCount
            );
        }
        return String.format(
                "Избран е нечетен брой отбори (%d). Ако турнирът бъде оставен и потвърден така, %d отбора ще бъдат "
                        + "поставени директно в следващия кръг (служебно класиране / bye), за да се запълни "
                        + "схема от %d отбора.",
                teamCount, byeCount, targetBracketSize
        );
    }

    private record IncomingSlot(Match targetMatch, MatchSlot slot) {
    }
}
