package controllers;

import java.util.ArrayList;
import java.util.List;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Dialog;
import javafx.scene.control.ButtonType;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import model.Person;
import model.Pet;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import model.ReliefRequest;
import model.RequestStatus;
import model.Shelter;

/**
 * Volunteer's claimed requests, where a shelter is chosen for each one.
 * @author nate sheffield
 */
public class MyAssignmentsController extends PageController {
    private final VBox list = new VBox(18);
    private final Label message = RequestCards.message();

    /**
     * Creates the controller; JavaFX calls this when loading the FXML.
     */
    public MyAssignmentsController() { }

    /**
     * Builds the page.
     */
    @Override
    protected void build() {
        eyebrowLabel.setText("Requests you claimed");
        body.getChildren().addAll(message, list);
        refresh();
    }

    /**
     * Redraws the assignment cards.
     */
    private void refresh() {
        draw();
        Pages.fit(list);
    }

    /**
     * Builds the summary and cards.
     */
    private void draw() {
        list.getChildren().clear();
        List<ReliefRequest> mine = Pages.app().getMyAssignments();
        list.getChildren().add(RequestCards.summary(
                mine.size() + (mine.size() == 1 ? " assignment in progress" : " assignments in progress"),
                "Start the work, check in shelter-bound households, then mark complete",
                Pages.pill("● On assignment", "green")));
        if (mine.isEmpty()) {
            Button open = new Button("Open requests");
            open.getStyleClass().add("rh-btn-primary");
            open.setOnAction(e -> Pages.go("openrequests"));
            list.getChildren().add(RequestCards.empty("No assignments yet",
                    "Claim a request from Open requests to see it here.", open));
            return;
        }
        for (ReliefRequest request : mine) {
            boolean shelterBound = request.requiresShelterCheckIn();
            Shelter current = Pages.shelter(request.getDestinationShelterId());
            List<Shelter> choices = new ArrayList<>();
            for (Shelter shelter : Pages.shelters()) {
                if (shelter == current || shelter.canAccommodate(request)) choices.add(shelter);
            }
            ComboBox<Shelter> picker = new ComboBox<>(FXCollections.observableArrayList(choices));
            picker.setPromptText("Choose a shelter");
            picker.setConverter(new StringConverter<>() {
                @Override public String toString(Shelter shelter) { return shelter == null ? "" : shelter.getName(); }
                @Override public Shelter fromString(String text) { return null; }
            });
            picker.setValue(current);
            picker.setMaxWidth(Double.MAX_VALUE);

            Button assign = new Button(current == null ? "Assign to shelter" : "Update shelter assignment");
            assign.getStyleClass().add(current == null ? "rh-btn-primary" : "rh-btn-secondary");
            assign.disableProperty().bind(picker.valueProperty().isNull());
            assign.setOnAction(e -> {
                Shelter chosen = picker.getValue();
                if (Pages.app().selectShelter(request.getRequestId(), chosen)) {
                    if (Pages.save()) RequestCards.say(message, "Request assigned to " + chosen.getName() + ".");
                } else {
                    RequestCards.say(message, chosen.getName() + " can't take this household. Choose another shelter.");
                }
                refresh();
            });

            Button household = new Button("Complete household details");
            household.getStyleClass().add("rh-btn-secondary");
            household.setDisable(current != null && current.hasAdmission(request.getRequestId()));
            household.setOnAction(e -> editHousehold(request));
            Button checkIn = new Button(current != null && current.hasAdmission(request.getRequestId())
                    ? "Save check-in again" : "Check in household");
            checkIn.getStyleClass().add("rh-btn-secondary");
            checkIn.setDisable(current == null);
            checkIn.setOnAction(e -> {
                if (current.hasAdmission(request.getRequestId()) || Pages.app().checkIn(request.getRequestId(), current)) {
                    RequestCards.say(message, Pages.save()
                            ? "Household checked in. You can now complete the trip."
                            : "Check-in is in memory but could not be saved. Retry saving before closing the app.");
                } else {
                    RequestCards.say(message, current.checkInProblem(request, Pages.user()));
                }
                refresh();
            });
            Button progress;
            if (request.getStatus() == RequestStatus.ASSIGNED) {
                progress = new Button(shelterBound ? "Start trip" : "Start work");
                progress.setOnAction(e -> {
                    if (Pages.app().startRequest(request.getRequestId())) {
                        if (Pages.save()) {
                            RequestCards.say(message, shelterBound
                                    ? "Trip started. Check in the household on arrival, then mark complete."
                                    : "Work started. Mark complete when the assistance is delivered.");
                        }
                    } else {
                        RequestCards.say(message, "This trip could not be started.");
                    }
                    refresh();
                });
            } else {
                progress = new Button("Mark complete");
                progress.setDisable(shelterBound && (current == null || !current.hasAdmission(request.getRequestId())));
                progress.setOnAction(e -> {
                    if (Pages.app().finishRequest(request.getRequestId())) {
                        RequestCards.say(message, Pages.save()
                                ? "Request marked complete. Thank you for helping!"
                                : "Completion could not be saved. Keep the app open and retry saving.");
                    } else {
                        RequestCards.say(message, shelterBound ? "Check the household into its selected shelter before completing the trip." : "Only the assigned volunteer can complete an in-progress request.");
                    }
                    refresh();
                });
            }
            progress.getStyleClass().add(!progress.isDisabled() ? "rh-btn-primary" : "rh-btn-secondary");

            VBox panel = new VBox(6, Pages.label("Assign this request to a shelter", "rh-value"), picker);
            if (current != null) panel.getChildren().add(RequestCards.fact("ASSIGNED SHELTER", current.getName()));
            if (choices.isEmpty()) panel.getChildren().add(Pages.label("No shelter has room for this household right now.", "pg-error-text"));
            panel.getStyleClass().add("pg-review");
            HBox status = new HBox(Pages.pill(Pages.statusName(request.getStatus()), Pages.statusTone(request.getStatus())));
            status.setAlignment(Pos.CENTER_LEFT);
            if (shelterBound) {
                list.getChildren().add(RequestCards.card(request, "Volunteer assigned",
                        new Node[] {status, panel}, assign, household, checkIn, progress));
            } else {
                list.getChildren().add(RequestCards.card(request, "Volunteer assigned",
                        new Node[] {status, Pages.label("Provide the requested assistance; no shelter check-in is needed.", "pg-small")}, progress));
            }
        }
    }

    private void editHousehold(ReliefRequest request) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Complete household details");
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        TextArea people = new TextArea(request.getFamilyMembers().stream()
                .map(p -> p.getFirstName() + ", " + p.getLastName() + ", " + p.getAge())
                .collect(java.util.stream.Collectors.joining("\n")));
        people.setPromptText("First name, last name, age — one traveler per line");
        people.setPrefRowCount(5);
        people.setWrapText(true);
        TextField pets = new TextField(request.getPets().stream()
                .map(p -> p.name() + " (" + p.species() + ")")
                .collect(java.util.stream.Collectors.joining(", ")));
        pets.setPromptText("Buddy (dog), Luna (cat), or None");
        Label problem = Pages.label("", "pg-error-text");
        dialog.getDialogPane().setContent(new VBox(10,
                Pages.label("Enter " + request.getNumberOfPeopleNeeded() + " travelers and "
                        + request.getNumberOfAnimals() + " pets to match this request.", "rh-value"),
                people, pets, problem));
        dialog.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(
                javafx.event.ActionEvent.ACTION, event -> {
                    try {
                        List<Person> names = RequestFormController.parsePeople(people.getText(), request.getFamilyMembers());
                        List<Pet> animals = RequestFormController.parsePets(pets.getText());
                        if (!Pages.app().updateTravelingHousehold(request.getRequestId(), names, animals)) {
                            problem.setText("Match the recorded traveler and pet counts. Checked-in households cannot be edited.");
                            event.consume();
                        } else if (!Pages.save()) {
                            problem.setText("Details could not be saved. Retry before closing the app.");
                            event.consume();
                        } else {
                            RequestCards.say(message, "Household details saved. You can now check in at the assigned shelter.");
                            refresh();
                        }
                    } catch (IllegalArgumentException exception) {
                        problem.setText("Use first name, last name, age for each traveler and Name (species) for each pet.");
                        event.consume();
                    }
                });
        dialog.showAndWait();
    }
}