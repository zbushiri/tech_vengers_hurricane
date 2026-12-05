package controllers;

import java.nio.file.Path;
import javafx.concurrent.Task;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.util.StringConverter;
import java.util.List;
import javafx.scene.control.Label;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import location.RoutePlan;
import model.HurricaneReliefApp.TripSheetExport;
import javafx.scene.layout.VBox;
import model.ReliefRequest;
import model.TripSheetDetails;
import model.Shelter;

/**
 * Exports a printable trip sheet (pickup and shelter directions) for each assignment.
 * @author nate sheffield
 */
public class TripSheetController extends PageController {

    /**
     * Creates the controller; JavaFX calls this when loading the FXML.
     */
    public TripSheetController() { }

    /**
     * Builds one card per assignment.
     */
    @Override
    protected void build() {
        eyebrowLabel.setText("Directions for your assignments");
        List<ReliefRequest> trips = Pages.app().getMyAssignments();
        if (trips.isEmpty()) {
            Button open = new Button("Open requests");
            open.getStyleClass().add("rh-btn-primary");
            open.setOnAction(e -> Pages.go("openrequests"));
            body.getChildren().add(RequestCards.empty("No trips yet",
                    "Claim a request to make a trip sheet.", open));
            return;
        }
        for (ReliefRequest request : trips) {
            boolean shelterTrip = request.requiresShelterCheckIn();
            Shelter shelter = shelterTrip ? Pages.shelter(request.getDestinationShelterId()) : null;
            Label status = Pages.label(shelterTrip && shelter == null ? "Choose a destination before exporting." : "", "pg-small");
            TitledPane sheet = new TitledPane("Trip sheet preview", null);
            sheet.setAnimated(false);
            sheet.setMaxWidth(Double.MAX_VALUE);
            sheet.getStyleClass().add("trip-preview");
            sheet.setVisible(false);
            sheet.setManaged(false);
            Button export = new Button("Export trip sheet PDF");
            export.getStyleClass().add("rh-btn-primary");
            boolean eligible = !shelterTrip || (shelter != null
                    && (shelter.hasAdmission(request.getRequestId()) || shelter.canAccommodate(request)));
            export.setDisable(!eligible);
            if (shelterTrip && shelter != null && !eligible) {
                status.setText("This shelter can no longer accept the household. Choose another destination.");
            }
            ComboBox<Shelter> picker = new ComboBox<>();
            picker.setPromptText("Choose a shelter");
            picker.setAccessibleText("Destination shelter");
            picker.setConverter(new StringConverter<>() {
                @Override public String toString(Shelter item) { return item == null ? "" : item.getName(); }
                @Override public Shelter fromString(String value) { return null; }
            });
            if (shelterTrip) {
                picker.getItems().addAll(Pages.shelters().stream()
                        .filter(item -> item == shelter || item.canAccommodate(request)).toList());
                picker.setValue(shelter);
                picker.setDisable(shelter != null && shelter.hasAdmission(request.getRequestId()));
                picker.setOnAction(event -> {
                    Shelter selected = picker.getValue();
                    Shelter previous = Pages.shelter(request.getDestinationShelterId());
                    if (selected == null || selected == previous) return;
                    if (!Pages.app().selectShelter(request.getRequestId(), selected)) {
                        picker.setValue(previous);
                        status.setText("This shelter cannot be assigned to the household.");
                        return;
                    }
                    sheet.setContent(null);
                    sheet.setVisible(false);
                    sheet.setManaged(false);
                    if (Pages.save()) {
                        status.setText("Destination set to " + selected.getName() + ".");
                    } else {
                        status.setText("Destination changed for this session. The change could not be saved.");
                    }
                    export.setDisable(false);
                });
                if (picker.getItems().isEmpty()) {
                    status.setText("No shelter currently has the required space and services.");
                }
            }
            Label contactSummary = Pages.label(assignmentSummary(request), "pg-small");
            contactSummary.setWrapText(true);
            export.setOnAction(e -> export(request, export, picker, status, sheet));
            VBox card = Pages.card(
                    Pages.pill(Pages.statusName(request.getStatus()), Pages.statusTone(request.getStatus())),
                    Pages.label(Pages.typeName(request.getType()) + " · " + Pages.code(request), "pg-h3"),
                    RequestCards.fact(shelterTrip ? "PICKUP" : "SERVICE ADDRESS", request.getLocation()));
            if (shelterTrip) {
                card.getChildren().addAll(Pages.label("Destination shelter", "rh-value"), picker);
            }
            card.getChildren().addAll(contactSummary, export, status, sheet);
            body.getChildren().add(card);
        }
    }

    /**
     * Saves the trip sheet in the background (it uses the map API) and shows it.
     * @param request the assignment
     * @param button the export button
     * @param picker destination selector
     * @param status status text
     * @param sheet where the sheet is shown
     */
    private void export(ReliefRequest request, Button button, ComboBox<Shelter> picker,
            Label status, TitledPane sheet) {
        button.setDisable(true);
        boolean locked = picker.isDisabled();
        picker.setDisable(true);
        status.setText("Getting directions...");
        var app = Pages.app();
        Task<TripSheetExport> task = new Task<>() {
            @Override protected TripSheetExport call() throws Exception {
                return app.exportTripSheetPdf(request.getRequestId(),
                        Path.of(System.getProperty("hurricane.tripSheetDir", "tripsheets")));
            }
        };
        task.setOnSucceeded(event -> {
            TripSheetExport result = task.getValue();
            button.setDisable(false);
            picker.setDisable(locked);
            status.setText("Saved to " + result.file().toAbsolutePath());
            sheet.setContent(buildPreview(result.request(), result));
            sheet.setVisible(true);
            sheet.setManaged(true);
            sheet.setExpanded(true);
        });
        task.setOnFailed(event -> {
            button.setDisable(false);
            picker.setDisable(locked);
            status.setText("Could not make the trip sheet: " + task.getException().getMessage());
        });
        Thread.ofVirtual().start(task);
    }

    private VBox buildPreview(ReliefRequest request, TripSheetExport result) {
        boolean transport = result.shelter() != null;
        VBox preview = new VBox(14);
        preview.getStyleClass().add("trip-preview-body");

        VBox stops = section(transport ? "Trip stops" : "Service visit");
        stops.getStyleClass().add("trip-stops");
        stops.getChildren().addAll(highlight("Start", result.departureAddress()),
                highlight(transport ? "Pickup" : "Service address", request.getLocation()));
        if (transport) {
            stops.getChildren().add(highlight("Destination shelter",
                    result.shelter().getName() + "\n" + result.shelter().getAddress()));
        }
        preview.getChildren().add(stops);

        String medical = request.getMedicalNeeds();
        if (medical != null && !medical.isBlank()) {
            VBox needs = section("Medical needs");
            needs.getStyleClass().add("trip-needs");
            needs.getChildren().add(Pages.label(medical, "trip-preview-copy"));
            preview.getChildren().add(needs);
        }

        TripSheetDetails details = TripSheetDetails.from(request);
        VBox contact = section("Contact");
        contact.getChildren().addAll(highlight("Name", recorded(details.contact().name())),
                highlight("Callback phone", recorded(details.contact().phone())),
                highlight("Email", recorded(details.contact().email())));
        VBox household = section("Household");
        household.getChildren().add(Pages.label(details.householdSummary(), "trip-preview-address"));
        details.people().forEach(person -> household.getChildren().add(Pages.label(person, "trip-preview-copy")));
        details.pets().forEach(pet -> household.getChildren().add(Pages.label(pet, "trip-preview-copy")));
        if (!details.legacyPetNotes().isBlank()) {
            household.getChildren().add(highlight("Pet notes", details.legacyPetNotes()));
        }
        preview.getChildren().addAll(contact, household);
        String notes = request.getAssignmentNotes();
        if (notes != null && !notes.isBlank()) {
            VBox notesSection = section("Assignment notes");
            notesSection.getChildren().add(Pages.label(notes, "trip-preview-copy"));
            preview.getChildren().add(notesSection);
        }

        preview.getChildren().add(directions(transport ? "Volunteer to pickup" : "Volunteer to service address",
                result.firstLeg()));
        if (transport) preview.getChildren().add(directions("Pickup to shelter", result.secondLeg()));
        return preview;
    }

    private static String recorded(String value) { return value.isBlank() ? "Not recorded" : value; }

    private static String assignmentSummary(ReliefRequest request) {
        TripSheetDetails details = TripSheetDetails.from(request);
        var contact = details.contact();
        String contactMethod = contact.hasContactMethod()
                ? String.join(" · ", java.util.stream.Stream.of(contact.phone(), contact.email())
                        .filter(value -> !value.isBlank()).toList())
                : "Not recorded";
        return details.householdSummary() + " · Contact: " + contactMethod;
    }

    private static VBox section(String title) {
        VBox section = new VBox(8, Pages.label(title, "trip-preview-heading"));
        section.getStyleClass().add("trip-preview-section");
        return section;
    }

    private static VBox highlight(String label, String value) {
        return new VBox(3, Pages.label(label, "trip-preview-kicker"),
                Pages.label(value, "trip-preview-address"));
    }

    private static VBox directions(String title, RoutePlan route) {
        VBox section = section(title);
        if (route == null || route.instructions().isEmpty()) {
            section.getChildren().add(Pages.label("Directions unavailable. Use the addresses above to plan this leg.",
                    "trip-preview-copy"));
            return section;
        }
        section.getChildren().add(Pages.label(String.format("%.1f mi", route.distanceMeters() / 1609.344),
                "trip-preview-kicker"));
        int number = 1;
        for (String instruction : route.instructions()) {
            Label step = Pages.label(instruction, "trip-preview-copy");
            HBox.setHgrow(step, Priority.ALWAYS);
            HBox row = new HBox(9, Pages.label(Integer.toString(number++), "trip-step-number"), step);
            row.getStyleClass().add("trip-step-row");
            section.getChildren().add(row);
        }
        return section;
    }
}
