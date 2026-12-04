package controllers;
import java.io.IOException;
import java.util.ArrayList;

import javafx.animation.PauseTransition;
import javafx.concurrent.Task;
import javafx.concurrent.Worker;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label; // CHANGE: for the status label
import javafx.scene.web.WebView;
import javafx.util.Duration;
import location.*; // CHANGE: our location package
import netscape.javascript.JSObject;
import techvengers_hurricane.App; // CHANGE: to find map.html

/**
 * Shows addresses and driving routes on a Leaflet map inside a WebView.
 * Adapted from the instructor's LocationApp MapController.
 * @author Team Tech-vengers
 */
public class MapController {

    @FXML
    private WebView webView;
    @FXML
    private Label statusLabel; // CHANGE: shows loading/errors on screen
    @FXML
    private Label routeDetailsLabel;
    @FXML
    private ComboBox<String> travelModeCombo;
    @FXML
    private Button backButton;
    private MapLocation[] locationsToShow;
    private ArrayList<Coordinates> routePointsToShow;
    private String backScene;
    private Address routeStart;
    private Address routeEnd;

    /**
     * Creates the controller; JavaFX calls this when loading the FXML.
     */
    public MapController() { } // CHANGE: javadoc plugin wants a documented constructor

    /**
     * Sets the FXML scene opened by the Back button.
     * @param backScene FXML name without the file extension
     */
    public void setBackScene(String backScene) {
        this.backScene = backScene;
    }

    /**
     * Hides the Back button when the map is shown inside another page.
     */
    public void hideBackButton() {
        backButton.setVisible(false);
        backButton.setManaged(false);
    }

    /**
     * Sets the location used when a shelter marker's route option is selected.
     * @param routeStart signed-in user's saved address or the USC fallback
     */
    public void setRouteStart(Address routeStart) {
        this.routeStart = routeStart;
    }

    @FXML
    private void initialize() {
        statusLabel.setText("University of South Carolina");
        travelModeCombo.getItems().addAll("Drive", "Walk", "Bike");
        travelModeCombo.setValue("Drive");
        webView.getEngine().getLoadWorker().stateProperty().addListener(
                (observable, oldState, newState) -> {
                    if (newState == Worker.State.SUCCEEDED) {
                        PauseTransition pause =
                                new PauseTransition(Duration.millis(250));

                        pause.setOnFinished(event -> {
                            JSObject window = (JSObject) webView.getEngine()
                                    .executeScript("window");
                            window.setMember("javaMap", this);
                            showLocationsOnMap();
                            drawRouteOnMap();
                        });

                        pause.play();
                    }
                }
        );
        loadMapPage();
    }

    /**
     * Shows a single address on the map
     * @param address The address to show
     */
    public void showAddressOnMap(Address address) {
        showAddressesOnMap(new Address[]{address});
    }

    /**
     * Shows an array of addresses on points on a map
     * @param addresses The array of addresses to show
     */
    public void showAddressesOnMap(Address[] addresses) {
        if (addresses == null || addresses.length == 0) {
            throw new IllegalArgumentException(
                    "You must provide at least one address."
            );
        }

        Task<MapLocation[]> task = new Task<>() {
            @Override
            protected MapLocation[] call() throws Exception {
                MapLocation[] locations = new MapLocation[addresses.length];

                for (int i = 0; i < addresses.length; i++) {
                    Coordinates coordinates = MapTools.getInstance()
                            .getCoordinates(addresses[i]);

                    locations[i] = new MapLocation(
                            addresses[i],
                            coordinates
                    );
                }

                return locations;
            }
        };

        task.setOnSucceeded(event -> {
            locationsToShow = task.getValue();
            statusLabel.setText(locationsToShow.length + " shelters"); // CHANGE
            loadMapPage();
        });

        task.setOnFailed(event -> {
            statusLabel.setText("Showing USC. Shelter locations could not load.");
        });

        Thread backgroundThread = new Thread(task);
        backgroundThread.setDaemon(true);
        backgroundThread.start();
    }

    private void loadMapPage() {
        String mapPage = App.class // CHANGE: map.html is next to home.fxml, not in controllers/
                .getResource("map.html")
                .toExternalForm();

        webView.getEngine().load(mapPage);
    }

    private void showLocationsOnMap() {
        if (locationsToShow == null) {
            return;
        }

        StringBuilder javascript = new StringBuilder(
                "window.showLocations(["
        );

        for (int i = 0; i < locationsToShow.length; i++) {
            MapLocation location = locationsToShow[i];

            double latitude = location.getCoordinates().getLatitude();
            double longitude = location.getCoordinates().getLongitude();
            String address = location.getAddress().toString();

            javascript.append("{")
                    .append("latitude: ")
                    .append(latitude)
                    .append(", longitude: ")
                    .append(longitude)
                    .append(", address: ")
                    .append(makeJavaScriptString(address))
                    .append("}");

            if (i < locationsToShow.length - 1) {
                javascript.append(",");
            }
        }

        javascript.append("]);");

        webView.getEngine().executeScript(javascript.toString());
    }

    private String makeJavaScriptString(String text) {
        return "'" + text
                .replace("\\", "\\\\")
                .replace("'", "\\'")
                + "'";
    }

    /**
     * Shows a route line on map from one address to another
     * @param startingAddress The address the route starts from
     * @param endingAddress The address the route ends on
     */
    public void showRouteOnMap(Address startingAddress, Address endingAddress) {
        routeStart = startingAddress;
        routeEnd = endingAddress;
        loadSelectedRoute();
    }

    /**
     * Receives a shelter and travel mode selected from a map marker popup.
     * @param address shelter address shown by the marker
     * @param mode Drive, Walk, or Bike
     */
    public void routeToAddress(String address, String mode) {
        Address destination = Address.fromString(address);
        if (routeStart == null || destination == null) {
            statusLabel.setText("A starting location and shelter are required.");
            return;
        }

        routeEnd = destination;
        boolean modeChanged = !mode.equals(travelModeCombo.getValue());
        travelModeCombo.setValue(mode);
        if (!modeChanged) loadSelectedRoute();
    }

    /** Recalculates the route when the user changes travel mode. */
    @FXML
    private void changeTravelMode() {
        if (routeStart != null && routeEnd != null) {
            loadSelectedRoute();
        }
    }

    private void loadSelectedRoute() {
        String mode = travelModeCombo.getValue();
        String profile = "Walk".equals(mode) ? "foot-walking"
                : "Bike".equals(mode) ? "cycling-regular" : "driving-car";
        statusLabel.setText("Loading " + mode.toLowerCase() + " route...");
        routeDetailsLabel.setText(routeStart + "  →  " + routeEnd);

        Task<DrivingRoute> task = new Task<>() {
            @Override
            protected DrivingRoute call() throws Exception {
                return MapTools.getInstance()
                        .getRouteForMode(routeStart, routeEnd, profile);
            }
        };

        task.setOnSucceeded(event -> {
            DrivingRoute route = task.getValue();

            locationsToShow = new MapLocation[]{
                    route.getStartingLocation(),
                    route.getEndingLocation()
            };

            routePointsToShow = route.getRoutePoints();
            statusLabel.setText(mode + " route to selected shelter");

            loadMapPage();
        });

        task.setOnFailed(event -> {
            statusLabel.setText(mode + " route could not load. Try another mode.");
        });

        Thread backgroundThread = new Thread(task);
        backgroundThread.setDaemon(true);
        backgroundThread.start();
    }

    private void drawRouteOnMap() {
        if (routePointsToShow == null) {
            return;
        }

        StringBuilder javascript = new StringBuilder(
                "window.showRoute(["
        );

        for (int i = 0; i < routePointsToShow.size(); i++) {
            Coordinates point = routePointsToShow.get(i);

            javascript.append("[")
                    .append(point.getLatitude())
                    .append(",")
                    .append(point.getLongitude())
                    .append("]");

            if (i < routePointsToShow.size() - 1) {
                javascript.append(",");
            }
        }

        javascript.append("]);");

        webView.getEngine().executeScript(javascript.toString());
    }

    /** Returns to the page that opened the shared map. */
    @FXML
    private void goBack() {
        if (backScene != null) {
            try {
                App.setRoot(backScene);
            } catch (IOException exception) {
                statusLabel.setText("Could not return to the previous page.");
            }
            return;
        }
        Pages.go("shelters");
    }
}