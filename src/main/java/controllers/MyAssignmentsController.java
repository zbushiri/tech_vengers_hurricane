package controllers;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.Priority;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.stage.Stage;
import javafx.util.StringConverter;
import model.HurricaneReliefApp.RequestAction;
import model.ReliefRequest;
import model.RequestStatus;
import model.Shelter;
import techvengers_hurricane.App;

/**
 * Volunteer's claimed requests, where a shelter is chosen for each one.
 * @author nate sheffield
 */
public class MyAssignmentsController extends PageController {
    private final VBox list = new VBox(9);
    private final Label message = RequestCards.message();
    @FXML private ScrollPane assignmentsScroll;
    private OpenRequestsPanel requests;

    /**
     * Creates the controller; JavaFX calls this when loading the FXML.
     */
    public MyAssignmentsController() { }

    /**
     * Builds the page.
     */
    @Override
    protected void build() {
        eyebrowLabel.setText("Active work and open resident requests");
        requests = new OpenRequestsPanel(assignmentsScroll, message, () -> {
            refresh();
            assignmentsScroll.setVvalue(0);
        });
        body.getChildren().addAll(message, list, requests);
        refresh();
        if (Pages.openVolunteerRequests) javafx.application.Platform.runLater(this::scrollToRequests);
    }

    private void scrollToRequests() {
        if (body.getScene() == null) return;
        body.applyCss();
        body.layout();
        double range = body.getHeight() - assignmentsScroll.getViewportBounds().getHeight();
        if (range > 0) assignmentsScroll.setVvalue(Math.min(1, requests.getLayoutY() / range));
    }

    private void refresh() {
        draw();
        requests.refresh();
    }

    /**
     * Builds the summary and cards.
     */
    private void draw() {
        list.getChildren().clear();
        List<ReliefRequest> mine = Pages.app().getMyAssignments();
        list.getChildren().add(Pages.label("Current assignment", "pg-h2"));
        if (mine.isEmpty()) {
            list.getChildren().add(Pages.label("No active assignment. Claim an open request to get started.", "rh-muted"));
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
            picker.setAccessibleText("Destination shelter");
            picker.setMaxWidth(Double.MAX_VALUE);

            Button assign = new Button(current == null ? "Assign to shelter" : "Update shelter assignment");
            picker.setMinWidth(0);
            assign.getStyleClass().add(current == null ? "rh-btn-primary" : "rh-btn-secondary");
            assign.disableProperty().bind(picker.valueProperty().isNull());
            assign.setOnAction(e -> {
                Shelter chosen = picker.getValue();
                if (Pages.saveRequestAction(request, RequestAction.SELECT_SHELTER, chosen)) {
                    RequestCards.say(message, "Request assigned to " + chosen.getName() + ".");
                } else {
                    RequestCards.say(message, chosen.getName() + " can't take this household. Choose another shelter.");
                }
                refresh();
            });

            Button checkIn = new Button(current != null && current.hasAdmission(request.getRequestId())
                    ? "Household checked in" : "Check in household");
            checkIn.getStyleClass().add("rh-btn-secondary");
            checkIn.setDisable(current == null || current.hasAdmission(request.getRequestId()));
            checkIn.setOnAction(e -> {
                if (Pages.saveRequestAction(request, RequestAction.CHECK_IN, current)) {
                    RequestCards.say(message, "Household checked in.");
                } else {
                    RequestCards.say(message, current.checkInProblem(request, Pages.user()));
                }
                refresh();
            });
            Button progress;
            if (request.getStatus() == RequestStatus.ASSIGNED) {
                progress = new Button(shelterBound ? "Start trip" : "Start work");
                progress.setDisable(shelterBound && current == null);
                progress.setOnAction(e -> {
                    if (Pages.saveRequestAction(request, RequestAction.START, null)) {
                        RequestCards.say(message, shelterBound
                                ? "Trip started. Check in the household on arrival, then mark complete."
                                : "Work started. Mark complete when the assistance is delivered.");
                    } else {
                        RequestCards.say(message, "This trip could not be started.");
                    }
                    refresh();
                });
            } else {
                progress = new Button("Mark complete");
                progress.setDisable(shelterBound && (current == null || !current.hasAdmission(request.getRequestId())));
                progress.setOnAction(e -> {
                    if (Pages.saveRequestAction(request, RequestAction.COMPLETE, null)) {
                        RequestCards.say(message, "Request marked complete. Thank you for helping!");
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
            release.setOnAction(event -> confirmReturn(release, request));

            FlowPane title = new FlowPane(10, 5,
                    Pages.label(Pages.typeName(request.getType()), "rh-card-title"),
                    Pages.pill(Pages.statusName(request.getStatus()), Pages.statusTone(request.getStatus())));
            var contact = request.getTripContact();
            VBox stop = RequestCards.fact(shelterBound ? "PICKUP ADDRESS" : "SERVICE ADDRESS", request.getLocation());
            VBox resident = RequestCards.fact("RESIDENT CONTACT", Pages.requester(request));
            if (!contact.phone().isBlank()) resident.getChildren().add(Pages.label(contact.phone(), "rh-muted"));
            if (!contact.email().isBlank()) resident.getChildren().add(Pages.label(contact.email(), "rh-muted"));
            VBox need = RequestCards.fact("HELP NEEDED", Pages.story(request));
            need.getChildren().add(Pages.label(Pages.household(request), "rh-muted"));
            if (request.getMedicalNeeds() != null && !request.getMedicalNeeds().isBlank()) {
                need.getChildren().add(Pages.label("Medical needs: " + request.getMedicalNeeds(), "assignment-medical"));
            }
            VBox route = new VBox(8, stop);
            route.getStyleClass().add("assignment-route");
            try {
                var preview = App.createAssignmentRoutePreview(request);
                VBox.setVgrow(preview, Priority.ALWAYS);
                route.getChildren().add(preview);
            } catch (IOException e) {
                route.getChildren().add(Pages.label("Route preview unavailable", "rh-muted"));
            }
            need.getStyleClass().add("assignment-fact");
            resident.getStyleClass().add("assignment-fact");

            boolean checkedIn = current != null && current.hasAdmission(request.getRequestId());
            VBox nextStep = new VBox(8, Pages.label("Next steps", "pg-h3"));
            nextStep.getStyleClass().add("assignment-next");
            if (shelterBound) {
                var destination = Pages.label("Destination shelter", "pg-field-label");
                destination.setLabelFor(picker);
                nextStep.getChildren().addAll(destination, picker);
                if (choices.isEmpty()) {
                    nextStep.getChildren().add(Pages.label("No shelter has room for this household right now.", "pg-error-text"));
                }
                FlowPane shelterActions = new FlowPane(6, 6, assign);
                if (current != null && (request.getStatus() == RequestStatus.IN_PROGRESS || checkedIn)) {
                    shelterActions.getChildren().add(checkIn);
                }
                nextStep.getChildren().add(shelterActions);
            }
            Button export = new Button("Trip sheet");
            VBox sheet = TripSheetPanel.create(request, current, export);
            GridPane actions = new GridPane();
            actions.getStyleClass().add("assignment-actions");
            actions.setHgap(6);
            for (double width : new double[] { 28, 44, 28 }) {
                ColumnConstraints column = new ColumnConstraints();
                column.setPercentWidth(width);
                actions.getColumnConstraints().add(column);
            }
            for (Button action : List.of(progress, release, export)) {
                action.setWrapText(true);
                action.setMinWidth(0);
                action.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
            }
            actions.addRow(0, progress, release, export);
            nextStep.getChildren().add(actions);
            VBox left = new VBox(8, need, resident, nextStep);
            VBox.setVgrow(nextStep, Priority.ALWAYS);
            var columns = Pages.twoColumns(left, route, 12);
            GridPane.setFillHeight(left, true);
            GridPane.setFillHeight(route, true);
            VBox card = Pages.card(title, columns, sheet);
            card.getStyleClass().add("assignment-current");
            list.getChildren().add(card);
        }
    }

    private void confirmReturn(Button anchor, ReliefRequest request) {
        Label title = Pages.label("Return to open requests?", "rh-title");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        SVGPath cross = new SVGPath();
        cross.setContent("M 1 1 L 9 9 M 9 1 L 1 9");
        cross.getStyleClass().add("volunteer-verification-cross");
        Button close = new Button("", cross);
        close.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        close.setAccessibleText("Close confirmation");
        close.getStyleClass().add("account-modal-close");
        HBox header = new HBox(12, title, spacer, close);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("account-modal-header");

        Label explanation = Pages.label("This assignment will be available for another volunteer to claim.", "rh-muted");
        VBox copy = new VBox(explanation);
        copy.getStyleClass().add("account-modal-body");
        copy.setAlignment(Pos.CENTER_LEFT);
        VBox.setVgrow(copy, Priority.ALWAYS);
        Button keep = new Button("Keep assignment");
        keep.getStyleClass().add("rh-btn-secondary");
        keep.setDefaultButton(true);
        keep.setCancelButton(true);
        Button confirm = new Button("Return request");
        confirm.getStyleClass().add("rh-btn-primary");
        HBox actions = new HBox(10, keep, confirm);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.getStyleClass().addAll("account-modal-footer", "assignment-confirm-actions");

        VBox card = new VBox(header, copy, actions);
        card.getStyleClass().add("account-modal");
        StackPane content = new StackPane(card);
        content.getStyleClass().addAll("account-modal-shell", "assignment-confirm");
        for (String stylesheet : List.of("myassignments.css", "account.css")) {
            content.getStylesheets().add(MyAssignmentsController.class
                    .getResource("/techvengers_hurricane/" + stylesheet).toExternalForm());
        }

        Runnable dismiss = () -> ((Stage) content.getScene().getWindow()).close();
        close.setOnAction(event -> dismiss.run());
        keep.setOnAction(event -> dismiss.run());
        confirm.setOnAction(event -> {
            dismiss.run();
            if (Pages.saveRequestAction(request, RequestAction.RETURN, null)) {
                RequestCards.say(message, "Request returned to the volunteer queue.");
            }
            refresh();
        });
        Pages.showProfileDialog(anchor, content, "Return to open requests", 464, 212);
    }

}
