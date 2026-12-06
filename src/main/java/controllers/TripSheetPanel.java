package controllers;

import java.nio.file.Path;
import java.util.Locale;
import javafx.concurrent.Task;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import location.RoutePlan;
import model.HurricaneReliefApp.TripSheetExport;
import model.ReliefRequest;
import model.Shelter;
import model.ShelterList;
import model.TripSheetDetails;

/** Inline trip sheet actions and printable preview for an assignment. */
final class TripSheetPanel {
    private TripSheetPanel() { }

    static VBox create(ReliefRequest request, Shelter shelter, Button export) {
        boolean needsShelter = request.requiresShelterCheckIn();
        boolean eligible = !needsShelter || (shelter != null
                && (shelter.hasAdmission(request.getRequestId()) || shelter.canAccommodate(request)));
        Label status = Pages.label(needsShelter && shelter == null ? "Assign a shelter to enable PDF export."
                : eligible ? "" : "This shelter can no longer accept the household. Choose another destination.", "rh-muted");
        status.getStyleClass().add("trip-preview-status");
        status.managedProperty().bind(status.textProperty().isNotEmpty());
        status.visibleProperty().bind(status.managedProperty());

        TitledPane sheet = new TitledPane("Trip sheet preview", null);
        sheet.setAnimated(false);
        sheet.setMaxWidth(Double.MAX_VALUE);
        sheet.getStyleClass().add("trip-preview");
        sheet.setVisible(false);
        sheet.setManaged(false);
        export.getStyleClass().add("rh-btn-secondary");
        export.setDisable(!eligible);
        export.setOnAction(e -> export(request, export, status, sheet));

        var panel = new VBox(8, status, sheet);
        panel.getStyleClass().add("assignment-trip-sheet");
        panel.managedProperty().bind(status.managedProperty().or(sheet.managedProperty()));
        panel.visibleProperty().bind(panel.managedProperty());
        return panel;
    }

    /**
     * Saves the trip sheet in the background (it uses the map API) and shows it.
     * @param request the assignment
     * @param button the export button
     * @param status status text
     * @param sheet where the sheet is shown
     */
    private static void export(ReliefRequest request, Button button, Label status, TitledPane sheet) {
        button.setDisable(true);
        status.setText("Preparing directions and PDF…");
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
            status.setText("Saved to " + result.file().toAbsolutePath());
            sheet.setContent(buildPreview(result));
            sheet.setVisible(true);
            sheet.setManaged(true);
            sheet.setExpanded(true);
        });
        task.setOnFailed(event -> {
            button.setDisable(false);
            status.setText("Could not make the trip sheet: " + task.getException().getMessage());
        });
        Thread.ofVirtual().start(task);
    }

    private static VBox buildPreview(TripSheetExport result) {
        ReliefRequest request = result.request();
        boolean transport = result.shelter() != null;
        VBox preview = new VBox(12);
        preview.getStyleClass().add("trip-preview-body");

        VBox header = new VBox(3,
                Pages.label("GAMECOCK RELIEF NETWORK", "trip-preview-kicker"),
                Pages.label("Volunteer trip sheet", "trip-preview-title"),
                Pages.label(transport ? "Shelter transport" : "Service assignment", "trip-preview-muted"));
        header.getStyleClass().add("trip-preview-header");
        preview.getChildren().add(header);

        VBox stops = section(transport ? "Trip stops" : "Service visit");
        stops.getChildren().addAll(stop("01", "Start", result.departureAddress()),
                stop("02", transport ? "Pickup address" : "Service address", request.getLocation()));
        if (transport) {
            stops.getChildren().add(stop("03", "Destination shelter",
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
        var volunteer = request.getAssignedVolunteer();
        VBox contact = section("Contacts");
        VBox resident = new VBox(7, field("Resident contact", details.contact().name()),
                field("Callback phone", details.contact().phone()), field("Email", details.contact().email()));
        var volunteerField = field("Volunteer", (volunteer.getFirstName() + " " + volunteer.getLastName()).strip());
        contact.getChildren().add(Pages.twoColumns(resident, volunteerField, 12));

        VBox household = section("Household");
        household.getChildren().add(Pages.label(details.peopleLabel(), "trip-preview-address"));
        details.people().forEach(person -> household.getChildren().add(Pages.label(person, "trip-preview-copy")));
        var pets = new VBox(4, Pages.label(details.petsLabel(), "trip-preview-address"));
        details.pets().forEach(pet -> pets.getChildren().add(Pages.label(pet, "trip-preview-copy")));
        if (!details.legacyPetNotes().isBlank()) {
            pets.getChildren().add(field("Pet notes", details.legacyPetNotes()));
        }
        household.getChildren().add(pets);
        var notes = request.getAssignmentNotes();
        VBox notesSection = section("Assignment notes");
        notesSection.getChildren().add(Pages.label(notes.isBlank() ? "No assignment notes." : notes,
                notes.isBlank() ? "trip-preview-muted" : "trip-preview-copy"));
        var detailsRow = Pages.twoColumns(household, notesSection, 12);
        javafx.scene.layout.GridPane.setFillHeight(household, true);
        javafx.scene.layout.GridPane.setFillHeight(notesSection, true);
        preview.getChildren().addAll(contact, detailsRow);

        preview.getChildren().add(directions(transport ? "Volunteer to pickup" : "Volunteer to service address",
                result.firstLeg()));
        if (transport) preview.getChildren().add(directions("Pickup to shelter", result.secondLeg()));
        return preview;
    }

    private static VBox section(String title) {
        VBox section = new VBox(8, Pages.label(title, "trip-preview-heading"));
        section.getStyleClass().add("trip-preview-section");
        return section;
    }

    private static VBox field(String label, String value) {
        var field = new VBox(2, Pages.label(label, "trip-preview-kicker"),
                Pages.label(value == null || value.isBlank() ? "Unavailable" : value, "trip-preview-copy"));
        field.setMinWidth(0);
        return field;
    }

    private static HBox stop(String number, String label, String address) {
        VBox text = field(label, address);
        text.getChildren().getLast().getStyleClass().add("trip-preview-address");
        HBox.setHgrow(text, Priority.ALWAYS);
        HBox row = new HBox(10, Pages.label(number, "trip-step-number"), text);
        row.getStyleClass().add("trip-stop");
        return row;
    }

    private static VBox directions(String title, RoutePlan route) {
        VBox section = section(title);
        if (route == null) {
            section.getChildren().add(Pages.label("Directions unavailable. Use the addresses above to plan this leg.",
                    "trip-preview-muted"));
            return section;
        }
        var distance = Pages.label(String.format(Locale.US, "%.1f mi", route.distanceMeters() / ShelterList.METERS_PER_MILE),
                "trip-preview-distance");
        section.getChildren().add(distance);
        int number = 1;
        for (String instruction : route.instructions()) {
            Label step = Pages.label(instruction, "trip-preview-copy");
            step.setMinWidth(0);
            HBox.setHgrow(step, Priority.ALWAYS);
            HBox row = new HBox(9, Pages.label(Integer.toString(number++), "trip-step-number"), step);
            row.getStyleClass().add("trip-step-row");
            section.getChildren().add(row);
        }
        return section;
    }
}
