package com.model;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import location.RoutePlan;
import model.*;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

public class AssignmentIntegrityTest {
    private static final String HOME = "1101 Lincoln Street, Columbia, SC 29201";
    private static final String DEST = "1400 Greene Street, Columbia, SC 29208";
    private HurricaneReliefApp app;
    private ReliefRequest request;
    private Shelter shelter;
    private Runnable duringRoute = () -> {};

    @org.junit.After public void clearFixtures() {
        UserList.getInstance().getUsers().clear();
        ShelterList.getInstance().getShelters().clear();
        ReliefRequestCatalog.getInstance().getRequests().clear();
    }

    @Before public void setup() {
        UserList.getInstance().getUsers().clear();
        ShelterList.getInstance().getShelters().clear();
        ReliefRequestCatalog.getInstance().getRequests().clear();
        User resident = new User("resident", "sample");
        resident.getRoles().add(AccountRole.RESIDENT);
        assertTrue(UserList.getInstance().addUser(resident));
        var volunteer = new VolunteerProfile(new User("volunteer", "sample"), List.of(),
                List.of(), BackgroundCheckStatus.VERIFIED, true, AvailabilityStatus.AVAILABLE);
        volunteer.setAddress(HOME);
        assertTrue(UserList.getInstance().addUser(volunteer));
        shelter = new Shelter(UUID.randomUUID(), "Test shelter", DEST, 10, 0,
                ShelterStatus.OPEN, new ArrayList<>());
        ShelterList.getInstance().addShelter(shelter);
        app = new HurricaneReliefApp((from, to) -> {
            duringRoute.run();
            return new RoutePlan(1000, List.of("Continue"));
        });
        assertTrue(app.login("resident", "sample"));
        request = app.submitHouseholdRequest(RequestType.TRANSPORTATION, "Ride needed", HOME,
                List.of(new Person("Test", "Resident", 30, new ArrayList<>())), List.of(), "");
        assertNotNull(request);
        app.logout();
        assertTrue(app.login("volunteer", "sample"));
        assertTrue(app.claimRequest(request.getRequestId()));
        assertTrue(app.selectShelter(request.getRequestId(), shelter));
    }

    @Test public void exportRejectsShelterThatClosedAfterSelection() throws Exception {
        assertTrue(app.updateShelter(shelter, ShelterStatus.CLOSED, List.of()));
        assertFalse(shelter.canAccommodate(request));
        var directory = Files.createTempDirectory("closed-shelter-test");
        assertThrows(IllegalStateException.class, () -> app.exportTripSheetPdf(request.getRequestId(), directory));
        try (var files = Files.list(directory)) {
            assertEquals(0, files.count());
        }
    }

    @Test public void releasingDuringExportCancelsExportCleanly() {
        duringRoute = () -> {
            if (request.getAssignedVolunteer() != null) assertTrue(app.releaseAssignment(request.getRequestId()));
        };
        assertThrows(IllegalStateException.class,
                () -> app.exportTripSheetPdf(request.getRequestId(), Files.createTempDirectory("release-export-audit")));
    }

    @Test public void inProgressRequestCannotBeEdited() {
        assertTrue(app.startRequest(request.getRequestId()));
        app.logout();
        assertTrue(app.login("resident", "sample"));
        assertFalse(app.canEditRequest(request));
        assertTrue(app.canCancelRequest(request));
        assertEquals(shelter.getShelterId(), request.getDestinationShelterId());
        assertEquals(RequestStatus.IN_PROGRESS, request.getStatus());
    }

    @Test public void distinctHouseholdsAtOneAddressCanBothBeServed() {
        User secondResident = new User("secondresident", "sample");
        secondResident.getRoles().add(AccountRole.RESIDENT);
        assertTrue(UserList.getInstance().addUser(secondResident));
        assertTrue(app.login("secondresident", "sample"));
        assertTrue(app.submitReliefRequest(RequestType.TRANSPORTATION, "Different family", HOME, 1));
        ReliefRequest second = app.getMyRequests().getFirst();
        assertNull(second.getIsDuplicateOf());
        assertTrue(second.isClaimable());
    }

    @Test public void occupiedShelterCannotBeShownAsOpen() {
        shelter.setOccupancy(shelter.getCapacity());
        assertTrue(app.updateShelter(shelter, ShelterStatus.OPEN, List.of()));
        assertEquals(ShelterStatus.FULL, shelter.getStatus());
        assertFalse(shelter.hasSpace());
    }

    @Test public void pendingVolunteerCannotReadAvailableRequests() {
        var pending = new VolunteerProfile(new User("pending", "sample"), List.of(), List.of(),
                BackgroundCheckStatus.PENDING, true, AvailabilityStatus.AVAILABLE);
        assertTrue(UserList.getInstance().addUser(pending));
        assertTrue(app.releaseAssignment(request.getRequestId()));
        assertTrue(app.login("pending", "sample"));
        assertTrue(app.getOpenRequestsForVolunteers().isEmpty());
        assertTrue(app.getRecommendedRequests().isEmpty());
    }
}
