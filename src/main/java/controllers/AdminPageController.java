package controllers;

import java.io.IOException;

import javafx.fxml.FXML;
import techvengers_hurricane.App;

/**
 * Supplies shared navigation for the unfinished administrator scenes.
 */
public class AdminPageController {
    /** Returns to the administrator dashboard shell. */
    @FXML
    private void backToDashboard() throws IOException {
        App.setRoot("adminhome");
    }
}
