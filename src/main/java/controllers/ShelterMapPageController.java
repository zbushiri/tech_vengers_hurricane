package controllers;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.layout.HBox;

/** Hosts the shelter map inside the signed-in dashboard layout. */
public class ShelterMapPageController {
    @FXML private MapController mapController;
    @FXML private Button requestHelpButton;
    @FXML private HBox locationAction;

    @FXML
    private void initialize() {
        mapController.useDashboardHeader(locationAction);
        Pages.configureRequestHelp(requestHelpButton);
    }

    public MapController map() {
        return mapController;
    }
}
