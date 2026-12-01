package controllers;

import java.io.IOException;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import model.User;
import techvengers_hurricane.App;

/**
 * Fills the simple administrative dashboard shell.
 */
public class AdminHomeController {
    @FXML private Label welcomeLabel;
    @FXML private Label roleLabel;

    /** Shows the signed-in administrator's basic information. */
    @FXML
    private void initialize() {
        User user = App.getReliefApp().getCurrentUser();
        if (user != null) {
            welcomeLabel.setText("Welcome, " + user.getFirstName());
            roleLabel.setText(user.getRoles().toString());
        }
    }

    /** Returns to the welcome screen. */
    @FXML
    private void logout() throws IOException {
        App.getReliefApp().logout();
        App.setRoot("home");
    }

    /** Opens the relief-request management shell. */
    @FXML private void openRequests() throws IOException { App.setRoot("adminrequests"); }

    /** Opens the shelter management shell. */
    @FXML private void openShelters() throws IOException { App.setRoot("adminshelters"); }

    /** Opens the volunteer management shell. */
    @FXML private void openVolunteers() throws IOException { App.setRoot("adminvolunteers"); }

    /** Opens the user management shell. */
    @FXML private void openUsers() throws IOException { App.setRoot("adminusers"); }
}
