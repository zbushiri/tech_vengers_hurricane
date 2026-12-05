package controllers;

import java.util.ArrayList;
import java.util.List;
import javafx.collections.FXCollections;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ButtonType;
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

            Button release = new Button("Return to open requests");
            release.getStyleClass().add("rh-btn-secondary");
            release.setDisable(current != null && current.hasAdmission(request.getRequestId()));
            release.setOnAction(event -> {
                Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                        "Return this assignment so another volunteer can claim it?", ButtonType.YES, ButtonType.CANCEL);
                if (confirm.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.YES) return;
                if (Pages.app().releaseAssignment(request.getRequestId()) && Pages.save()) {
                    RequestCards.say(message, "Request returned to the volunteer queue.");
                }
                refresh();
            });

            VBox panel = new VBox(6, Pages.label("Assign this request to a shelter", "rh-value"), picker);
            if (current != null) panel.getChildren().add(RequestCards.fact("ASSIGNED SHELTER", current.getName()));
            if (choices.isEmpty()) panel.getChildren().add(Pages.label("No shelter has room for this household right now.", "pg-error-text"));
            panel.getStyleClass().add("pg-review");
            if (shelterBound) {
                list.getChildren().add(RequestCards.card(request, "Volunteer assigned",
                        new Node[] {panel}, assign, checkIn, progress, release));
            } else {
                list.getChildren().add(RequestCards.card(request, "Volunteer assigned",
                        new Node[] {Pages.label("Provide the requested assistance; no shelter check-in is needed.", "pg-small")}, progress, release));
            }
        }
    }
}
