package controllers;

import java.io.IOException;
import java.io.UncheckedIOException;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import model.User;
import techvengers_hurricane.App;

/** Allows verified volunteers to record completed background checks. */
public class VolunteerVerificationController {
    @FXML private Button closeButton;
    @FXML private VBox candidates;
    @FXML private Label feedback;

    static void show(Node anchor) {
        if (!Pages.app().canVerifyVolunteers()) return;
        var loader = new FXMLLoader(App.class.getResource("verifyvolunteers.fxml"));
        try {
            Pages.showProfileDialog(anchor, loader.load(), "Verify volunteers", 590, 460);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @FXML
    private void initialize() {
        feedback.managedProperty().bind(feedback.textProperty().isNotEmpty());
        feedback.visibleProperty().bind(feedback.managedProperty());
        refresh();
    }

    private void refresh() {
        candidates.getChildren().clear();
        var pending = Pages.app().getPendingVolunteers();
        if (pending.isEmpty()) {
            candidates.getChildren().add(Pages.card(Pages.label("No pending volunteers", "pg-h3")));
            return;
        }
        for (User candidate : pending) {
            String name = (candidate.getFirstName() + " " + candidate.getLastName()).strip();
            if (name.isBlank()) name = candidate.getUsername();
            VBox identity = new VBox(4, Pages.label(name, "pg-h3"),
                    Pages.label("@" + candidate.getUsername(), "rh-muted"));
            identity.setMinWidth(0);
            HBox.setHgrow(identity, Priority.ALWAYS);

            Button verify = new Button("Verify");
            verify.setAccessibleText("Verify " + name);
            verify.getStyleClass().add("rh-btn-primary");
            verify.setMinWidth(Button.USE_PREF_SIZE);
            verify.setOnAction(event -> verify(candidate));
            HBox row = new HBox(12, identity, verify);
            row.setAlignment(Pos.CENTER_LEFT);
            candidates.getChildren().add(Pages.card(row));
        }
    }

    private void verify(User candidate) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Confirm that the background check for " + candidate.getUsername() + " has been completed and approved.",
                ButtonType.OK, ButtonType.CANCEL);
        confirm.setTitle("Confirm verification");
        confirm.setHeaderText(null);
        confirm.initOwner(closeButton.getScene().getWindow());
        if (confirm.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        try {
            if (Pages.app().verifyAndSaveVolunteer(candidate.getUsername())) {
                showFeedback("Volunteer verified.", false);
                refresh();
            } else {
                showFeedback("This volunteer could not be verified.", true);
                refresh();
            }
        } catch (IOException e) {
            showFeedback(e.getMessage(), true);
        }
    }

    private void showFeedback(String message, boolean error) {
        feedback.getStyleClass().setAll("label", error ? "pg-error-text" : "rh-value");
        feedback.setText(message);
    }

    @FXML
    private void close() {
        ((Stage) closeButton.getScene().getWindow()).close();
    }
}
