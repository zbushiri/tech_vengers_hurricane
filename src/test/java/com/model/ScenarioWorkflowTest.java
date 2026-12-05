package com.model;

import static org.junit.Assert.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import location.Address;
import location.RoutePlan;
import location.RoutingService;
import model.*;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

/** Exercises the actual scenario services with deterministic, explicitly fictional test routes. */
public class ScenarioWorkflowTest {
    private static Path data;
    private HurricaneReliefApp app;
    private final RoutingService routes = (from, to) -> {
        if (from == null || to == null) throw new IOException("Invalid test address");
        double meters = to.getStreet().contains("Pisgah Church") ? 10000
                : to.getStreet().contains("Decker") ? 20000
                : to.getStreet().contains("Bluefield") ? 30000 : 1200;
        return new RoutePlan(meters, List.of("TEST ROUTE ONLY: depart " + from, "TEST ROUTE ONLY: arrive " + to));
    };

    @BeforeClass public static void isolateData() throws IOException {
        String folder = System.getProperty("hurricane.dataDir");
        if (folder == null) {
            folder = Files.createTempDirectory("hurricane-workflow-test-").toString();
            System.setProperty("hurricane.dataDir", folder);
        }
        data = Path.of(folder);
    }

    @Before public void loadFreshSeeds() throws IOException {
        Files.deleteIfExists(data.resolve("app-state.json"));
        UserList.getInstance().getUsers().clear();
        ShelterList.getInstance().getShelters().clear();
        ReliefRequestCatalog.getInstance().getRequests().clear();
        for (String name : List.of("users", "shelters", "requests", "hurricanes"))
            Files.copy(Path.of("json", name + ".json"), data.resolve(name + ".json"), StandardCopyOption.REPLACE_EXISTING);
        app = new HurricaneReliefApp(routes); app.initialize();
    }

    private ReliefRequest createHousehold() {
        String home = "25 Calhoun Street, Charleston, SC 29401";
        assertTrue(app.createAccount("David", "Carter", "dcarter@example.com", "803-555-0142", home,
                "dcarter", "carter2026", new ArrayList<>(List.of(AccountRole.RESIDENT)), home));
        assertTrue(app.login("dcarter", "carter2026"));
        ReliefRequest request = app.submitHouseholdRequest(RequestType.TRANSPORTATION, "Flooding; Sophie needs help", home,
                List.of(new Person("David", "Carter", 38, new ArrayList<>()),
                        new Person("Elena", "Carter", 36, new ArrayList<>()),
                        new Person("Sophie", "Carter", 9, new ArrayList<>(List.of("Asthma")))),
                List.of(new Pet("Buddy", "dog")), "Sophie needs asthma care");
        assertNotNull(request); app.logout(); return request;
    }

    private Shelter assign(ReliefRequest request) throws IOException {
        assertTrue(app.login("rosadelgado", "rosa2026"));
        Shelter shelter = app.findShelter(request);
        assertNotNull(shelter); assertTrue(app.claimRequest(request.getRequestId()));
        assertTrue(app.selectShelter(request.getRequestId(), shelter)); return shelter;
    }

    @Test public void medicalTransportHasHighPriorityAndStructuredPet() {
        ReliefRequest r = createHousehold(); assertEquals(PriorityLevel.HIGH, r.getPriority());
        assertEquals(3, r.getFamilyMembers().size()); assertEquals(1, r.getNumberOfAnimals());
        assertEquals("Buddy", r.getPets().get(0).name());
    }

    @Test public void sevenRequestsRecommendNearbyTransportationWithExplanation() {
        ReliefRequest r = createHousehold(); assertTrue(app.login("rosadelgado", "rosa2026"));
        List<RequestRecommendation> recommendations = app.getRecommendedRequests();
        assertEquals(7, recommendations.size()); assertSame(r, recommendations.get(0).request());
        assertTrue(recommendations.get(0).recommended());
        assertTrue(recommendations.get(0).explanation().contains("transportation"));
        assertTrue(recommendations.get(0).explanation().contains("driving miles"));
    }

    @Test public void unavailableRoutingNeverClaimsProximityIsKnown() {
        createHousehold(); HurricaneReliefApp offline = new HurricaneReliefApp((a,b) -> { throw new IOException("offline"); });
        assertTrue(offline.login("rosadelgado", "rosa2026"));
        assertTrue(offline.getRecommendedRequests().stream().noneMatch(RequestRecommendation::recommended));
        assertTrue(offline.getRecommendedRequests().get(0).explanation().contains("unavailable"));
    }

    @Test public void shelterSelectionUsesDrivingDistanceInsteadOfListOrder() throws IOException {
        ReliefRequest r = createHousehold();
        Shelter state = ShelterList.getInstance().getShelters().stream().filter(s -> s.getName().equals("Dent Middle School")).findFirst().orElseThrow();
        HurricaneReliefApp alternateRoads = new HurricaneReliefApp((a,b) -> new RoutePlan(
                b.getStreet().equals("2721 Decker Boulevard") ? 100 : 10000, List.of("TEST directions")));
        assertSame(state, alternateRoads.findShelter(r));
    }

    @Test public void excludesFullSheltersMissingServicesAndInsufficientPetSpace() throws IOException {
        ReliefRequest r = createHousehold();
        Shelter selected = app.findShelter(r); assertEquals("W.J. Keenan High School", selected.getName());
        assertTrue(selected.getAccommodations().containsAll(List.of(Accommodation.PET_FRIENDLY, Accommodation.MEDICAL_SUPPORT)));
        selected.setPetCapacity(0); assertNotSame(selected, app.findShelter(r));
        for (Shelter s : ShelterList.getInstance().getShelters()) s.setPetCapacity(0);
        assertNull(app.findShelter(r));
    }

    @Test public void unavailableShelterRoutesFailInsteadOfReturningFirstMatch() {
        ReliefRequest r = createHousehold();
        HurricaneReliefApp offline = new HurricaneReliefApp((a,b) -> { throw new IOException("offline"); });
        assertThrows(IOException.class, () -> offline.findShelter(r));
    }

    @Test public void volunteerCannotCompleteBeforeCheckInThroughFacadeOrModel() throws IOException {
        ReliefRequest r = createHousehold(); assign(r);
        assertFalse(app.completeRequest(r.getRequestId())); assertFalse(r.completeRequest(app.getCurrentUser()));
        assertEquals(RequestStatus.ASSIGNED, r.getStatus()); assertEquals("rosadelgado", r.getAssignedVolunteer().getUsername());
    }

    @Test public void volunteerCannotCompleteBeforeCheckIn() throws IOException {
        ReliefRequest r = createHousehold(); Shelter shelter = assign(r); app.logout();
        assertTrue(app.login("felixgrant", "felix2026")); assertFalse(app.completeRequest(r.getRequestId()));
        User other = app.getCurrentUser();
        assertFalse(r.completeRequest(other));
        assertTrue(shelter.checkIn(r, other));
        assertFalse(r.completeRequest(other));
        app.logout();
        assertTrue(app.login("rosadelgado", "rosa2026"));
        assertTrue(r.completeRequest(app.getCurrentUser()));
    }

    @Test public void checkInAddsThreeHumansOnePetAndCannotBeRepeated() throws IOException {
        ReliefRequest r = createHousehold(); Shelter s = assign(r); int occupancy = s.getOccupancy();
        app.logout(); assertTrue(app.login("felixgrant", "felix2026"));
        assertTrue(app.checkIn(r.getRequestId(), s)); assertEquals(occupancy + 3, s.getOccupancy());
        assertEquals(3, s.getOccupants().size()); assertEquals(List.of(new Pet("Buddy", "dog")), s.getPets());
        assertFalse(app.checkIn(r.getRequestId(), s)); assertEquals(occupancy + 3, s.getOccupancy());
        app.logout();
        assertTrue(app.login("dcarter", "carter2026"));
        assertFalse(app.canEditRequest(r));
        assertFalse(app.cancelRequest(r.getRequestId()));
        app.logout();
        assertTrue(app.login("rosadelgado", "rosa2026"));
        assertFalse(app.releaseAssignment(r.getRequestId()));
        assertTrue(app.completeRequest(r.getRequestId())); assertEquals(RequestStatus.FULFILLED, r.getStatus());
        assertEquals(AvailabilityStatus.AVAILABLE, r.getAssignedVolunteer().getAvailabilityStatus());
    }

    @Test public void checkInRechecksCapacityAtArrival() throws IOException {
        ReliefRequest r = createHousehold(); Shelter s = assign(r); app.logout(); app.login("felixgrant", "felix2026");
        s.setOccupancy(s.getCapacity() - 2); assertFalse(app.checkIn(r.getRequestId(), s)); assertFalse(s.hasAdmission(r.getRequestId()));
    }

    @Test public void assignmentRemainsVisibleAndCannotBeClaimedTwice() throws IOException {
        ReliefRequest r = createHousehold(); assign(r);
        assertTrue(app.getRecommendedRequests().stream().anyMatch(m -> m.request() == r && !m.recommended()));
        assertFalse(app.claimRequest(r.getRequestId()));
    }

    @Test public void tripSheetContainsBothLegsNamesAgesAndPetAndDoesNotOverwrite() throws IOException {
        ReliefRequest r = createHousehold(); assign(r);
        Path first = app.exportTripSheet(r.getRequestId(), data.resolve("trip-sheets"));
        Path second = app.exportTripSheet(r.getRequestId(), data.resolve("trip-sheets"));
        assertNotEquals(first, second); String text = Files.readString(first);
        for (String expected : List.of("David Carter, age 38", "Elena Carter, age 36", "Sophie Carter, age 9", "Buddy (dog)",
                "803-555-0142", "asthma", "Volunteer to pickup", "Pickup to shelter", "W.J. Keenan High School", "1 Vendue Range"))
            assertTrue("Missing " + expected, text.contains(expected));
    }

    @Test public void residentProvidedEmailOrPhoneIsUsedForTheVolunteerTripSheet() throws Exception {
        String home = "25 Calhoun Street, Charleston, SC 29401";
        assertTrue(app.createAccount("Sample", "Resident", "account@example.com", "803-555-0141", home,
                "contactresident", "Test!Password1", new ArrayList<>(List.of(AccountRole.RESIDENT)), home));
        assertTrue(app.login("contactresident", "Test!Password1"));
        List<Person> household = List.of(new Person("Sample", "Resident", 34, new ArrayList<>()));

        assertNull(app.submitHouseholdRequest(RequestType.FOOD, "Need food", home, household, List.of(), "", "abc", ""));
        assertNull(app.submitHouseholdRequest(RequestType.FOOD, "Need food", home, household, List.of(), "", "555-0145", ""));
        var defaultEmail = app.submitHouseholdRequest(RequestType.OTHER, "Need help", home, household, List.of(), "", "", " ");
        assertNotNull(defaultEmail);
        assertEquals("account@example.com", defaultEmail.getTripContact().email());
        assertNull(app.submitHouseholdRequest(RequestType.FOOD, "Need food", home, household, List.of(), "", "", "invalid"));
        ReliefRequest emailOnly = app.submitHouseholdRequest(RequestType.FOOD, "Need food", home,
                household, List.of(), "", "", "request@example.com");
        assertNotNull(emailOnly);
        ReliefRequest phoneOnly = app.submitHouseholdRequest(RequestType.SUPPLIES, "Need supplies", home,
                household, List.of(), "", "+1 (803) 555-0145", "");
        assertNotNull(phoneOnly);
        app.logout();

        assertTrue(app.login("rosadelgado", "rosa2026"));
        Path exports = Files.createTempDirectory("resident-contact");
        assertTrue(app.claimRequest(emailOnly.getRequestId()));
        assertFalse(app.canEditRequest(emailOnly));
        var byEmail = app.exportTripSheetPdf(emailOnly.getRequestId(), exports);
        assertEquals(new TripContact("Sample Resident", "", "request@example.com"), byEmail.request().getTripContact());
        try (var pdf = org.apache.pdfbox.Loader.loadPDF(byEmail.file().toFile())) {
            String text = new org.apache.pdfbox.text.PDFTextStripper().getText(pdf);
            assertTrue(text.contains("request@example.com"));
            assertFalse(text.contains("803-555-0141"));
            assertFalse(text.contains("account@example.com"));
        }

        assertTrue(app.completeRequest(emailOnly.getRequestId()));
        assertTrue(app.claimRequest(phoneOnly.getRequestId()));
        var byPhone = app.exportTripSheetPdf(phoneOnly.getRequestId(), exports);
        assertEquals(new TripContact("Sample Resident", "+1 (803) 555-0145", "account@example.com"), byPhone.request().getTripContact());
        try (var pdf = org.apache.pdfbox.Loader.loadPDF(byPhone.file().toFile())) {
            String text = new org.apache.pdfbox.text.PDFTextStripper().getText(pdf);
            assertTrue(text.contains("+1 (803) 555-0145"));
            assertTrue(text.contains("account@example.com"));
        }
    }

    @Test public void legacyServiceTripPreservesContactAndCountsAfterReload() throws Exception {
        ReliefRequest request = createHousehold();
        request.setType(RequestType.FOOD);
        request.setSubmittedBy(null);
        request.setDescription("Food delivery needed.\n  Phone: 803-555-0177");
        request.setFamilyMembers(List.of());
        request.setPets(List.of());
        request.setNumberOfAnimals(1);
        request.setAnimalNotes("One dog traveling");
        assertTrue(app.login("rosadelgado", "rosa2026"));
        assertTrue(app.claimRequest(request.getRequestId()));
        Path exportFolder = Files.createTempDirectory("legacy-trip-details");

        var first = app.exportTripSheetPdf(request.getRequestId(), exportFolder);
        try (var pdf = org.apache.pdfbox.Loader.loadPDF(first.file().toFile())) {
            String text = new org.apache.pdfbox.text.PDFTextStripper().getText(pdf);
            assertTrue(text.contains("Callback phone"));
            assertTrue(text.contains("803-555-0177"));
            assertTrue(text.contains("3 people without saved names"));
            assertTrue(text.contains("1 pet without saved details"));
            assertTrue(text.contains("One dog traveling"));
            assertEquals(text.indexOf("803-555-0177"), text.lastIndexOf("803-555-0177"));
        }

        var contact = new TripContact("", "803-555-0177", "");
        assertTrue(app.saveData());
        assertTrue(request.getFamilyMembers().isEmpty());
        assertEquals(1, request.getNumberOfAnimals());

        UserList.getInstance().getUsers().clear();
        ShelterList.getInstance().getShelters().clear();
        ReliefRequestCatalog.getInstance().getRequests().clear();
        var reloaded = new HurricaneReliefApp(routes);
        reloaded.initialize();
        assertTrue(reloaded.login("rosadelgado", "rosa2026"));
        ReliefRequest restored = ReliefRequestCatalog.getInstance().getRequest(request.getRequestId());
        assertEquals(contact, restored.getTripContact());
        assertEquals(1, restored.getNumberOfAnimals());
        assertEquals("One dog traveling", restored.getAnimalNotes());

        assertFalse(reloaded.canEditRequest(restored));
        var exported = reloaded.exportTripSheetPdf(restored.getRequestId(), exportFolder);
        try (var pdf = org.apache.pdfbox.Loader.loadPDF(exported.file().toFile())) {
            String text = new org.apache.pdfbox.text.PDFTextStripper().getText(pdf);
            assertTrue(text.contains("803-555-0177"));
            assertTrue(text.contains("3 people without saved names"));
            assertTrue(text.contains("1 pet without saved details"));
            assertEquals(text.indexOf("803-555-0177"), text.lastIndexOf("803-555-0177"));
        }
    }

    @Test public void tripSheetExportsLegacyAssignmentWhenRoutesAreUnavailable() throws IOException {
        ReliefRequest request = createHousehold();
        Shelter shelter = assign(request);
        request.setSubmittedBy(null);
        request.setFamilyMembers(List.of());
        HurricaneReliefApp offline = new HurricaneReliefApp((from, to) -> {
            throw new IOException("Routing unavailable");
        });
        assertTrue(offline.login("rosadelgado", "rosa2026"));
        String text = Files.readString(offline.exportTripSheet(request.getRequestId(), data.resolve("trip-sheets")));
        assertTrue(text.contains("3 people without saved names"));
        assertTrue(text.contains("Contact: unavailable"));
        assertTrue(text.contains("Directions unavailable"));
        assertTrue(text.contains(shelter.getAddress()));
    }

    @Test public void volunteerPdfContainsStopsAndPaginatesLongDirections() throws IOException {
        ReliefRequest request = createHousehold();
        Shelter shelter = assign(request);
        List<String> directions = java.util.stream.IntStream.rangeClosed(1, 32)
                .mapToObj(i -> "Continue along the marked road to checkpoint " + i).toList();
        HurricaneReliefApp appWithLongRoute = new HurricaneReliefApp(
                (from, to) -> new RoutePlan(4200, directions));
        assertTrue(appWithLongRoute.login("rosadelgado", "rosa2026"));
        var export = appWithLongRoute.exportTripSheetPdf(request.getRequestId(),
                Files.createTempDirectory("relief-pdf-preview"));
        assertTrue(export.file().toString().endsWith(".pdf"));
        try (var document = org.apache.pdfbox.Loader.loadPDF(export.file().toFile())) {
            assertTrue(document.getNumberOfPages() > 1);
            String text = new org.apache.pdfbox.text.PDFTextStripper().getText(document);
            assertTrue(text.contains("Volunteer trip sheet"));
            assertTrue(text.contains(shelter.getAddress()));
            assertTrue(text.contains("Buddy (dog)"));
            assertTrue(text.contains("Pickup to shelter"));
            assertTrue(text.contains("checkpoint 32"));
        }
    }

    @Test public void servicePdfUsesLabeledDefaultWhenVolunteerHasNoAddress() throws IOException {
        ReliefRequest request = createHousehold();
        request.setType(RequestType.FOOD);
        request.setDescription("Groceries needed.\nPhone: 803-555-0186");
        HurricaneReliefApp serviceApp = new HurricaneReliefApp((from, to) -> {
            assertEquals(HurricaneReliefApp.DEFAULT_DEPARTURE_ADDRESS, from.toString());
            assertEquals(request.getLocation(), to.toString());
            return new RoutePlan(950, List.of("Continue to the service address"));
        });
        assertTrue(serviceApp.login("rosadelgado", "rosa2026"));
        User volunteer = serviceApp.getCurrentUser();
        volunteer.setAddress("");
        volunteer.setLastKnownLocation("");
        assertTrue(serviceApp.claimRequest(request.getRequestId()));
        var export = serviceApp.exportTripSheetPdf(request.getRequestId(),
                Files.createTempDirectory("relief-service-preview"));
        assertTrue(export.departureAddress().contains("USC default"));
        try (var pdf = org.apache.pdfbox.Loader.loadPDF(export.file().toFile())) {
            String text = new org.apache.pdfbox.text.PDFTextStripper().getText(pdf);
            assertTrue(text.contains("Service address"));
            assertTrue(text.contains("803-555-0186"));
            assertFalse(text.contains("803-555-0142"));
            assertTrue(text.contains("USC default"));
            assertTrue(text.contains("Continue to the service address"));
        }
    }

    @Test public void datesDoNotShiftToPreviousDayInEasternTime() {
        java.util.TimeZone old = java.util.TimeZone.getDefault();
        try { java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("America/New_York"));
            assertTrue(app.getActiveHurricane().toString().contains("startDate=2026-10-21"));
            assertTrue(app.getActiveHurricane().toString().contains("endDate=2026-10-28"));
        } finally { java.util.TimeZone.setDefault(old); }
    }

    @Test public void rejectsInvalidHouseholdAndToleratesAddressWhitespace() {
        app.login("rosadelgado", "rosa2026");
        assertNull(app.submitHouseholdRequest(RequestType.TRANSPORTATION, "help", "address", List.of(), List.of(), ""));
        assertNotNull(Address.fromString("25 Calhoun Street,Charleston, SC   29401"));
        assertNull(Address.fromString("Charleston"));
    }

    @Test public void legacyCoordinateLocationFallsBackToStreetAddress() {
        User jim = UserList.getInstance().getUser("jimsmith");
        assertNull(Address.fromString(jim.getLastKnownLocation()));
        assertEquals("171 Ashley Avenue, Charleston, SC 29425", jim.getDepartureAddress());
        assertEquals(UserList.getInstance().getUser("rosadelgado").getLastKnownLocation(),
                UserList.getInstance().getUser("rosadelgado").getDepartureAddress());
    }

    @Test public void distantSpecialtyMatchIsNotRecommended() {
        createHousehold();
        HurricaneReliefApp far = new HurricaneReliefApp((a,b) -> new RoutePlan(100000, List.of("TEST long route")));
        assertTrue(far.login("rosadelgado", "rosa2026"));
        assertTrue(far.getRecommendedRequests().stream().noneMatch(RequestRecommendation::recommended));
    }

    @Test public void anotherVolunteerCanSeeRosasAssignment() throws IOException {
        ReliefRequest request = createHousehold(); assign(request); app.logout();
        User account = new User("observer", "pw"); account.setAddress("80 Broad Street, Charleston, SC 29401");
        VolunteerProfile other = new VolunteerProfile(account, List.of("transportation"), List.of(),
                BackgroundCheckStatus.VERIFIED, true, AvailabilityStatus.AVAILABLE);
        assertTrue(UserList.getInstance().addUser(other)); assertTrue(app.login("observer", "pw"));
        RequestRecommendation visible = app.getRecommendedRequests().stream().filter(m -> m.request() == request).findFirst().orElseThrow();
        assertEquals("rosadelgado", visible.request().getAssignedVolunteer().getUsername());
        assertFalse(visible.recommended()); assertFalse(app.claimRequest(request.getRequestId()));
    }

    @Test public void checkInRechecksPetCapacityAtArrival() throws IOException {
        ReliefRequest request = createHousehold(); Shelter shelter = assign(request); app.logout();
        assertTrue(app.login("felixgrant", "felix2026")); shelter.setPetCapacity(0);
        assertFalse(app.checkIn(request.getRequestId(), shelter)); assertEquals(90, shelter.getOccupancy());
    }

    @Test public void fullScenarioAndFreshJvmReloadPreserveAllRecords() throws Exception {
        new ScenarioUI(routes, data).run();
        assertTrue(Files.exists(data.resolve("snapshots/before/users.json")));
        assertTrue(Files.exists(data.resolve("snapshots/assigned/requests.json")));
        assertTrue(Files.exists(data.resolve("snapshots/checked-in/shelters.json")));
        Path output = data.resolve("restart.log");
        // Maven uses the classpath; VS Code may put the application and its dependencies on the module path.
        String classpath = String.join(java.io.File.pathSeparator,
                Path.of(ScenarioUI.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString(),
                System.getProperty("surefire.test.class.path", System.getProperty("java.class.path", "")),
                System.getProperty("jdk.module.path", ""));
        Process process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp", classpath, "model.ScenarioUI", "--verify", "--data-dir=" + data)
                .redirectErrorStream(true).redirectOutput(output.toFile()).start();
        if (!process.waitFor(20, TimeUnit.SECONDS)) { process.destroyForcibly(); fail("Restart verification timed out"); }
        String log = Files.readString(output); assertEquals(log, 0, process.exitValue());
        assertTrue(log, log.contains("Restart verified"));
        // Reload into empty shared stores to verify the persisted occupancy was not replayed.
        UserList.getInstance().getUsers().clear(); ShelterList.getInstance().getShelters().clear();
        ReliefRequestCatalog.getInstance().getRequests().clear(); app = new HurricaneReliefApp(routes); app.initialize();
        Shelter shelter = ShelterList.getInstance().getShelters().stream().filter(s -> s.getName().equals("W.J. Keenan High School")).findFirst().orElseThrow();
        assertEquals(93, shelter.getOccupancy()); assertEquals(3, shelter.getOccupants().size()); assertEquals(1, shelter.getPetOccupancy());
        assertTrue(app.login("felixgrant", "felix2026"));
        UUID requestId = shelter.getAdmissions().get(0).requestId(); assertFalse(app.checkIn(requestId, shelter));
    }
}
