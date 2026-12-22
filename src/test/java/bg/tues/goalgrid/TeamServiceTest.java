package bg.tues.goalgrid;

import bg.tues.goalgrid.data.memory.InMemoryMatchRepository;
import bg.tues.goalgrid.data.memory.InMemoryTeamRepository;
import bg.tues.goalgrid.data.memory.InMemoryTournamentRepository;
import bg.tues.goalgrid.domain.exception.DuplicateEntityException;
import bg.tues.goalgrid.domain.exception.EntityInUseException;
import bg.tues.goalgrid.domain.exception.EntityNotFoundException;
import bg.tues.goalgrid.domain.exception.ValidationException;
import bg.tues.goalgrid.domain.model.ParticipationStatus;
import bg.tues.goalgrid.domain.model.Team;
import bg.tues.goalgrid.domain.model.Tournament;
import bg.tues.goalgrid.domain.model.TournamentFormat;
import bg.tues.goalgrid.service.TeamService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TeamServiceTest {
    private InMemoryTournamentRepository tournamentRepository;
    private TeamService teamService;

    @BeforeEach
    void setUp() {
        InMemoryTeamRepository teamRepository = new InMemoryTeamRepository();
        InMemoryMatchRepository matchRepository = new InMemoryMatchRepository();
        this.tournamentRepository = new InMemoryTournamentRepository(teamRepository, matchRepository);
        this.teamService = new TeamService(teamRepository);
    }

    @Test
    void createAndRetrieveTeam_succeeds() {
        Team created = teamService.createTeam("  Levski Sofia  ", 1914, " https://example.com/levski.png ", " Coach A ");

        assertNotNull(created.getTeamId());
        assertEquals("Levski Sofia", created.getName());
        assertEquals(1914, created.getFoundedYear());
        assertEquals("https://example.com/levski.png", created.getEmblemUrl());
        assertEquals("Coach A", created.getCoachName());
        assertEquals(1, teamService.listTeams().size());
    }

    @Test
    void createTeam_withDuplicateName_throwsDuplicateEntityException() {
        teamService.createTeam("CSKA Sofia", 1948, null, "Coach B");

        assertThrows(DuplicateEntityException.class,
                () -> teamService.createTeam("CSKA Sofia", 1950, null, "Coach C"));
    }

    @Test
    void createTeam_withInvalidFoundedYearOrBlankFields_throwsValidationException() {
        assertThrows(ValidationException.class, () -> teamService.createTeam("", 1950, null, "Coach"));
        assertThrows(ValidationException.class, () -> teamService.createTeam("Team X", 1800, null, "Coach"));
        assertThrows(ValidationException.class, () -> teamService.createTeam("Team X", 2200, null, "Coach"));
        assertThrows(ValidationException.class, () -> teamService.createTeam("Team X", 1990, null, "  "));
    }

    @Test
    void updateTeam_updatesDetailsAndPreventsDuplicateRename() {
        Team t1 = teamService.createTeam("Botev", 1912, null, "Coach 1");
        teamService.createTeam("Slavia", 1913, null, "Coach 2");

        Team updated = teamService.updateTeam(t1.getTeamId(), "Botev Plovdiv", 1912, "/api/uploads/b.png", "Coach 1A");
        assertEquals("Botev Plovdiv", updated.getName());
        assertEquals("/api/uploads/b.png", updated.getEmblemUrl());
        assertEquals("Coach 1A", updated.getCoachName());

        assertThrows(DuplicateEntityException.class,
                () -> teamService.updateTeam(t1.getTeamId(), "Slavia", 1912, null, "Coach 1A"));
    }

    @Test
    void deleteTeam_whenUnused_succeedsAndWhenUsed_throwsEntityInUseException() {
        Team unused = teamService.createTeam("Unused FC", 2001, null, "Coach U");
        Team used = teamService.createTeam("Used FC", 2002, null, "Coach X");

        teamService.deleteTeam(unused.getTeamId());
        assertThrows(EntityNotFoundException.class, () -> teamService.getTeam(unused.getTeamId()));

        Tournament tournament = tournamentRepository.save(
                Tournament.createDraft("Cup", TournamentFormat.KNOCKOUT, LocalDate.of(2026, 12, 20))
        );
        tournamentRepository.saveParticipant(tournament.getTournamentId(), used.getTeamId(), ParticipationStatus.REGISTERED);

        EntityInUseException ex = assertThrows(EntityInUseException.class, () -> teamService.deleteTeam(used.getTeamId()));
        assertTrue(ex.getMessage().contains("Used FC"));
    }
}
