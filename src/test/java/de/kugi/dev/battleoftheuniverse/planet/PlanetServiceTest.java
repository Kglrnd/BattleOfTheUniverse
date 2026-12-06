package de.kugi.dev.battleoftheuniverse.planet;

import de.kugi.dev.battleoftheuniverse.planet.dto.AdminPlanetView;
import de.kugi.dev.battleoftheuniverse.planet.dto.PlanetMapperImpl;
import de.kugi.dev.battleoftheuniverse.planet.dto.SlotStatus;
import de.kugi.dev.battleoftheuniverse.planet.dto.SystemView;
import de.kugi.dev.battleoftheuniverse.user.User;
import de.kugi.dev.battleoftheuniverse.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlanetServiceTest {

    @Mock
    private PlanetRepository planetRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ApplicationEventPublisher events;

    private PlanetService service;

    @BeforeEach
    void setUp() {
        service = new PlanetService(planetRepository, userRepository, events, new PlanetMapperImpl(), UniverseSize.DEFAULT);
    }

    @Test
    void getSystemViewRejectsOutOfBoundsCoordinates() {
        assertThatThrownBy(() -> service.getSystemView(0, 1))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.getSystemView(1, SystemLayout.SYSTEMS_PER_GALAXY + 1))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void getSystemViewMarksVoidOccupiedAndFreeSlotsCorrectly() {
        int galaxy = 3;
        int system = 42;
        Set<Integer> usable = SystemLayout.usablePositions(galaxy, system);
        int occupiedPosition = usable.iterator().next();
        Planet planet = new Planet("Colony", 7L, galaxy, system, occupiedPosition, PlanetClass.TEMPERATE);

        when(planetRepository.findByGalaxyAndSystem(galaxy, system)).thenReturn(List.of(planet));

        SystemView view = service.getSystemView(galaxy, system);

        assertThat(view.slots()).hasSize(SystemLayout.MAX_POSITIONS);
        for (var slot : view.slots()) {
            if (!usable.contains(slot.position())) {
                assertThat(slot.status()).isEqualTo(SlotStatus.VOID);
            } else if (slot.position() == occupiedPosition) {
                assertThat(slot.status()).isEqualTo(SlotStatus.OCCUPIED);
                assertThat(slot.planet().name()).isEqualTo("Colony");
            } else {
                assertThat(slot.status()).isEqualTo(SlotStatus.FREE);
            }
        }
    }

    @Test
    void aPlanetOnAPositionTheLayoutNoLongerConsidersUsableStillShowsAsOccupied() {
        int galaxy = 4;
        int system = 92;
        Set<Integer> usable = SystemLayout.usablePositions(galaxy, system);
        int voidPosition = SystemLayout.MAX_POSITIONS; // find a position outside the usable set
        while (usable.contains(voidPosition)) {
            voidPosition--;
        }
        Planet planet = new Planet("Legacy Homeworld", 7L, galaxy, system, voidPosition, PlanetClass.TEMPERATE);
        when(planetRepository.findByGalaxyAndSystem(galaxy, system)).thenReturn(List.of(planet));

        SystemView view = service.getSystemView(galaxy, system);

        var slot = view.slots().get(voidPosition - 1);
        assertThat(slot.status()).isEqualTo(SlotStatus.OCCUPIED);
        assertThat(slot.planet().name()).isEqualTo("Legacy Homeworld");
    }

    @Test
    void isColonizableIsFalseForAVoidPosition() {
        int galaxy = 4;
        int system = 92;
        Set<Integer> usable = SystemLayout.usablePositions(galaxy, system);
        int voidPosition = SystemLayout.MAX_POSITIONS;
        while (usable.contains(voidPosition)) {
            voidPosition--;
        }

        assertThat(service.isColonizable(galaxy, system, voidPosition)).isFalse();
    }

    @Test
    void isColonizableIsFalseWhenAPlanetAlreadyOccupiesTheSlot() {
        int galaxy = 4;
        int system = 92;
        int position = SystemLayout.usablePositions(galaxy, system).iterator().next();
        when(planetRepository.findByGalaxyAndSystemAndPosition(galaxy, system, position))
                .thenReturn(Optional.of(new Planet("Taken", 1L, galaxy, system, position, PlanetClass.TEMPERATE)));

        assertThat(service.isColonizable(galaxy, system, position)).isFalse();
    }

    @Test
    void isColonizableIsTrueForAFreeUsableSlot() {
        int galaxy = 4;
        int system = 92;
        int position = SystemLayout.usablePositions(galaxy, system).iterator().next();
        when(planetRepository.findByGalaxyAndSystemAndPosition(galaxy, system, position)).thenReturn(Optional.empty());

        assertThat(service.isColonizable(galaxy, system, position)).isTrue();
    }

    @Test
    void createColonyPlanetAtRejectsAPositionThatIsNoLongerColonizable() {
        int galaxy = 4;
        int system = 92;
        int position = SystemLayout.usablePositions(galaxy, system).iterator().next();
        when(planetRepository.findByGalaxyAndSystemAndPosition(galaxy, system, position))
                .thenReturn(Optional.of(new Planet("Taken", 1L, galaxy, system, position, PlanetClass.TEMPERATE)));

        assertThatThrownBy(() -> service.createColonyPlanetAt(2L, "New Colony", galaxy, system, position))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void createColonyPlanetAtSavesAPlanetOnAFreeUsableSlot() {
        int galaxy = 4;
        int system = 92;
        int position = SystemLayout.usablePositions(galaxy, system).iterator().next();
        when(planetRepository.findByGalaxyAndSystemAndPosition(galaxy, system, position)).thenReturn(Optional.empty());
        when(planetRepository.save(org.mockito.ArgumentMatchers.any(Planet.class))).thenAnswer(inv -> inv.getArgument(0));

        Planet planet = service.createColonyPlanetAt(2L, "New Colony", galaxy, system, position);

        assertThat(planet.getOwnerId()).isEqualTo(2L);
        assertThat(planet.getPosition()).isEqualTo(position);
        assertThat(planet.isHomeworld()).isFalse();
    }

    @Test
    void renameUpdatesTheNameOfAnOwnedPlanetAndTrimsWhitespace() {
        Planet planet = new Planet("Old Name", 1L, 1, 1, 1, PlanetClass.TEMPERATE);
        when(planetRepository.findByIdAndOwnerId(5L, 1L)).thenReturn(Optional.of(planet));
        when(planetRepository.save(any(Planet.class))).thenAnswer(inv -> inv.getArgument(0));

        Planet renamed = service.rename(5L, 1L, "  New Name  ");

        assertThat(renamed.getName()).isEqualTo("New Name");
    }

    @Test
    void renameRejectsAPlanetNotOwnedByTheCaller() {
        when(planetRepository.findByIdAndOwnerId(5L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.rename(5L, 1L, "New Name"))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void listAllForAdminResolvesOwnerUsernamesAndFallsBackForUnknownOwners() {
        Planet ownedPlanet = new Planet("Owned", 1L, 1, 1, 1, PlanetClass.TEMPERATE);
        Planet orphanedPlanet = new Planet("Orphaned", 99L, 1, 1, 2, PlanetClass.TEMPERATE);
        when(planetRepository.findAll()).thenReturn(List.of(ownedPlanet, orphanedPlanet));

        User owner = new User("alice", "alice@example.com", "hash");
        owner.setId(1L);
        when(userRepository.findAllById(any())).thenReturn(List.of(owner));

        List<AdminPlanetView> views = service.listAllForAdmin();

        assertThat(views).hasSize(2);
        assertThat(views).filteredOn(v -> v.name().equals("Owned")).first()
                .satisfies(v -> assertThat(v.ownerUsername()).isEqualTo("alice"));
        assertThat(views).filteredOn(v -> v.name().equals("Orphaned")).first()
                .satisfies(v -> assertThat(v.ownerUsername()).isEqualTo("unknown"));
    }
}
