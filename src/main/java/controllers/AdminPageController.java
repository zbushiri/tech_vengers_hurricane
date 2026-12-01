package controllers;

import java.io.IOException;

import javafx.fxml.FXML;
import techvengers_hurricane.App;

/**
 * Supplies shared navigation for the unfinished administrator scenes.
 */
public class AdminPageController {
    /** Signs out and returns to the welcome scene. */
    @FXML
    private void logout() throws IOException {
        App.getReliefApp().logout();
        App.setRoot("home");
    }

    /** Returns to the administrator dashboard shell. */
    @FXML
    private void backToDashboard() throws IOException {
        App.setRoot("adminhome");
    }

    /** Opens the relief-request scene. */
    @FXML
    private void openRequests() throws IOException {
        App.setRoot("adminrequests");
    }

    /** Opens the shelter scene. */
    @FXML
    private void openShelters() throws IOException {
        App.setRoot("adminshelters");
    }

    /** Opens the shelter map and returns here when Back is pressed. */
    @FXML
    private void openMap() throws IOException {
        App.showAdminShelterMap();
    }

    /** Opens the volunteer scene. */
    @FXML
    private void openVolunteers() throws IOException {
        App.setRoot("adminvolunteers");
    }

    /** Opens the user scene. */
    @FXML
    private void openUsers() throws IOException {
        App.setRoot("adminusers");
    }
}
