package controllers;
import java.awt.Desktop;
import java.io.IOException;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeoutException;
import java.util.ArrayList;

import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.concurrent.Worker;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label; // CHANGE: for the status label
import javafx.scene.web.WebView;
import javafx.stage.Stage;
import javafx.stage.Window;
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
    @FXML private javafx.scene.control.TextArea directionsText;
    private Task<DrivingRoute> activeRoute;
    @FXML private javafx.scene.control.ListView<model.Shelter> shelterList;
    @FXML private Button shelterFilterButton;
    @FXML private javafx.scene.layout.Region shelterFilterChevron;
    @FXML private javafx.scene.control.ScrollPane shelterFilterMenu;
    @FXML private javafx.scene.layout.VBox shelterFilterOptions;
    private final java.util.EnumSet<ShelterFilter> shelterFilters =
            java.util.EnumSet.noneOf(ShelterFilter.class);
    private java.util.List<model.Shelter> mapShelters = java.util.List.of();
    private java.util.Set<String> visibleShelterAddresses = java.util.Set.of();

    @FXML private javafx.scene.layout.VBox shelterBrowse;
    @FXML private javafx.scene.layout.VBox shelterDetails;
    @FXML private javafx.scene.control.ScrollPane shelterDetailsScroll;
    @FXML private Label detailHeading;
    @FXML private javafx.scene.layout.VBox shelterOverview;
    @FXML private javafx.scene.layout.VBox shelterAmenities;
    @FXML private Label shelterName;
    @FXML private Label shelterAddress;
    @FXML private Label shelterBeds;
    @FXML private Label shelterTravelMode;
    @FXML private Label shelterTravelTime;
    @FXML private Label shelterArrival;
    @FXML private javafx.scene.layout.VBox shelterServices;
    @FXML private javafx.scene.layout.HBox shelterStatus;
    @FXML private Button closeShelterButton;
    private Address selectedShelterAddress;
    @FXML private Button manageShelterButton;
    private boolean shelterMap;
    private boolean mapReady;

    public void showShelters(java.util.List<model.Shelter> shelters) {
        shelterMap = true;
        detailHeading.setText("Shelter details");
        for (javafx.scene.Node item : java.util.List.of(closeShelterButton, shelterOverview, shelterAmenities)) {
            item.setVisible(true);
            item.setManaged(true);
        }
        showShelterPanel(false);
        shelterList.setCellFactory(view -> new javafx.scene.control.ListCell<>() {
            @Override protected void updateItem(model.Shelter shelter, boolean empty) {
                super.updateItem(shelter, empty);
                setText(null);
                setGraphic(null);
                if (empty || shelter == null) return;
                Label name = Pages.label(shelter.getName(), "map-shelter-name");
                Double drivingMiles = Pages.miles(shelter);
                String distance = drivingMiles == null
                        ? (Pages.isLoadingDistances() ? "Loading…" : "Distance unavailable")
                        : String.format("%.1f mi", drivingMiles);
                String status = Pages.shelterStatusPill(shelter).getText();
                Label state = new Label(status + "  ·  " + distance);
                state.getStyleClass().add("map-shelter-caption");
                state.setAccessibleText(status + ", " + distance);
                javafx.scene.layout.VBox summary = new javafx.scene.layout.VBox(3, name, state);
                javafx.scene.layout.HBox row = new javafx.scene.layout.HBox(10,
                        Pages.label("●", "map-list-dot", availabilityStyle(shelter)), summary);
                row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
                setGraphic(row);
            }
        });
        mapShelters = java.util.List.copyOf(shelters);
        shelterFilterOptions.getChildren().add(Pages.label("Availability", "map-filter-group"));
        for (ShelterFilter filter : ShelterFilter.values()) {
            if (filter == ShelterFilter.PET_FRIENDLY) {
                javafx.scene.control.Separator divider = new javafx.scene.control.Separator();
                divider.getStyleClass().add("map-filter-divider");
                shelterFilterOptions.getChildren().addAll(divider,
                        Pages.label("Accommodations", "map-filter-group"));
            }
            javafx.scene.control.CheckBox option = new javafx.scene.control.CheckBox(filter.toString());
            option.setMaxWidth(Double.MAX_VALUE);
            option.getStyleClass().add("map-filter-option");
            option.setOnAction(event -> {
                if (option.isSelected()) shelterFilters.add(filter);
                else shelterFilters.remove(filter);
                setFilterExpanded(true);
                filterShelters();
            });
            shelterFilterOptions.getChildren().add(option);
        }
        setFilterExpanded(false);
        filterShelters();
        Pages.loadDistances(routeStart, this::refreshShelterDistances);
        shelterList.refresh();
        shelterList.getSelectionModel().selectedItemProperty().addListener((observable, before, selected) -> {
            if (selected != null) {
                selectedShelterAddress = Address.fromString(selected.getAddress());
                updateShelterInfo(selected);
                showShelterPanel(true);
                showLocationsOnMap();
                showRouteOnMap(routeStart, selectedShelterAddress);
                closeShelterButton.requestFocus();
            }
        });
        Address[] addresses = shelters.stream().map(shelter -> Address.fromString(shelter.getAddress()))
                .filter(java.util.Objects::nonNull).toArray(Address[]::new);
        if (addresses.length > 0) showAddressesOnMap(addresses);
        else {
            shelterPinsLoaded = true;
            updateShelterCount();
        }
    }

    @FXML
    private void toggleShelterFilter() {
        setFilterExpanded(!shelterFilterMenu.isVisible());
    }

    private void setFilterExpanded(boolean expanded) {
        shelterFilterMenu.setVisible(expanded);
        shelterFilterMenu.setManaged(expanded);
        String selection = shelterFilters.isEmpty() ? "All shelters" : shelterFilters.size() + " selected";
        shelterFilterButton.setText("Filters · " + selection);
        shelterFilterChevron.setRotate(expanded ? 180 : 0);
        shelterFilterButton.setAccessibleText("Filter shelters, " + selection
                + (expanded ? ", expanded" : ", collapsed"));
    }

    private void filterShelters() {
        java.util.List<model.Shelter> matches = mapShelters.stream()
                .filter(this::matchesShelterFilters)
                .sorted(java.util.Comparator.comparing(Pages::miles, java.util.Comparator.nullsLast(Double::compareTo))
                        .thenComparing(model.Shelter::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
        shelterList.setPlaceholder(Pages.label("No shelters match these filters.", "map-shelter-caption"));
        visibleShelterAddresses = matches.stream()
                .map(shelter -> Address.fromString(shelter.getAddress()))
                .filter(java.util.Objects::nonNull)
                .map(Address::toString)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        shelterList.getItems().setAll(matches);
        updateShelterCount();
        shelterList.refresh();
        showLocationsOnMap();
    }

    private void updateShelterCount() {
        if (shelterList.getSelectionModel().getSelectedItem() != null) return;
        if (mapUnavailable) {
            statusLabel.setText("Map unavailable · " + shelterList.getItems().size() + " in the list");
            return;
        }
        int count = shelterList.getItems().size();
        statusLabel.setText(count + (count == 1 ? " location" : " locations"));
        if (!shelterPinsLoaded) {
            statusLabel.setTooltip(new javafx.scene.control.Tooltip("Loading shelter pins"));
            return;
        }
        java.util.Set<String> pinned = new java.util.HashSet<>();
        if (locationsToShow != null) {
            for (MapLocation pin : locationsToShow) pinned.add(pin.getAddress().toString());
        }
        long missing = shelterList.getItems().stream()
                .map(item -> Address.fromString(item.getAddress()))
                .filter(address -> address == null || !pinned.contains(address.toString())).count();
        if (missing > 0) statusLabel.setText(statusLabel.getText() + " · " + missing + " without pins");
        statusLabel.setTooltip(null);
    }

    private boolean matchesShelterFilters(model.Shelter shelter) {
        boolean statusSelected = false;
        boolean statusMatches = false;
        for (ShelterFilter filter : shelterFilters) {
            if (filter.status != null) {
                statusSelected = true;
                statusMatches |= shelter.getStatus() == filter.status;
            } else if (!shelter.getAccommodations().contains(filter.accommodation)) {
                return false;
            }
        }
        return !statusSelected || statusMatches;
    }

    private enum ShelterFilter {
        OPEN("Open now", model.ShelterStatus.OPEN, null),
        CLOSED("Closed", model.ShelterStatus.CLOSED, null),
        FULL("Full", model.ShelterStatus.FULL, null),
        PET_FRIENDLY("Pet friendly", null, model.Accommodation.PET_FRIENDLY),
        MEDICAL("Medical support", null, model.Accommodation.MEDICAL_SUPPORT),
        ACCESSIBLE("Wheelchair accessible", null, model.Accommodation.WHEELCHAIR_ACCESSIBLE);

        private final String label;
        private final model.ShelterStatus status;
        private final model.Accommodation accommodation;

        ShelterFilter(String label, model.ShelterStatus status, model.Accommodation accommodation) {
            this.label = label;
            this.status = status;
            this.accommodation = accommodation;
        }

        @Override public String toString() {
            return label;
        }
    }

    public void selectShelter(model.Shelter shelter) {
        shelterList.getSelectionModel().select(shelter);
    }

    /** Selects the matching row when a user clicks a map pin. */
    public void inspectShelter(String address) {
        if (!shelterMap) return;
        for (model.Shelter shelter : shelterList.getItems()) {
            if (address.equals(String.valueOf(Address.fromString(shelter.getAddress())))) {
                shelterList.getSelectionModel().select(shelter);
                shelterList.scrollTo(shelter);
                return;
            }
        }
    }

    private static String availabilityStyle(model.Shelter shelter) {
        return switch (shelter.getStatus()) {
            case OPEN -> "map-open";
            case CLOSED -> "map-closed";
            case FULL -> "map-full";
        };
    }

    private void updateShelterInfo(model.Shelter shelter) {
        shelterName.setText(shelter.getName());
        shelterAddress.setText(Pages.addressWithDistance(shelter));
        Label badge = Pages.shelterStatusPill(shelter);
        badge.getStyleClass().addAll("map-availability", availabilityStyle(shelter));
        shelterStatus.getChildren().setAll(badge);
        shelterBeds.setText(shelter.getAvailableSpaces() + " beds available");
        shelterServices.getChildren().clear();
        for (model.Accommodation service : shelter.getAccommodations()) {
            String name = switch (service) {
                case PET_FRIENDLY -> "Pets allowed";
                case MEDICAL_SUPPORT -> "Medical support";
                case WHEELCHAIR_ACCESSIBLE -> "Wheelchair accessible";
            };
            shelterServices.getChildren().add(Pages.label(name, "map-service"));
        }
        if (shelterServices.getChildren().isEmpty()) {
            shelterServices.getChildren().add(Pages.label("No accommodations listed", "map-shelter-caption"));
        }
        boolean canManage = Pages.app().getManagedShelters().contains(shelter);
        manageShelterButton.setVisible(canManage);
        manageShelterButton.setManaged(canManage);
        manageShelterButton.setOnAction(event -> {
            Pages.selectedShelter = shelter;
            Pages.go("shelterdetails");
        });
    }
    private void showShelterPanel(boolean selected) {
        shelterBrowse.setVisible(!selected);
        shelterBrowse.setManaged(!selected);
        shelterDetails.setVisible(selected);
        shelterDetails.setManaged(selected);
        if (selected) shelterDetailsScroll.setVvalue(0);
    }

    @FXML
    private void closeShelter() {
        if (activeRoute != null) activeRoute.cancel();
        activeRoute = null;
        selectedShelterAddress = null;
        routeEnd = null;
        routePointsToShow = null;
        shelterList.getSelectionModel().clearSelection();
        if (mapReady) webView.getEngine().executeScript("window.clearRoute()");
        filterShelters();
        showShelterPanel(false);
        shelterList.requestFocus();
    }

    @FXML
    private ComboBox<String> travelModeCombo;
    @FXML
    private Button backButton;
    @FXML
    private Button locateButton;
    @FXML private Label locateStatus;
    private DeviceLocationRequest locationRequest;
    private MapLocation[] locationsToShow;
    private boolean shelterPinsLoaded;
    private boolean mapUnavailable;
    private ArrayList<Coordinates> routePointsToShow;
    private String backScene;
    private Address routeStart;
    private Coordinates departureCoordinates;
    private Coordinates deviceCoordinates;
    private int departureLookup;
    private Address routeEnd;

    /**
     * Creates the controller; JavaFX calls this when loading the FXML.
     */
    public MapController() { } // CHANGE: javadoc plugin wants a documented constructor

    @FXML
    private void locateDevice() {
        if (locationRequest != null) {
            cancelLocationRequest();
            showLocationStatus("");
            return;
        }
        try {
            if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                showLocationStatus("No browser is available. You can use your saved address in Account.");
                return;
            }
            DeviceLocationRequest request = new DeviceLocationRequest();
            locationRequest = request;
            locateButton.setText("Cancel location");
            showLocationStatus("Select Share my location in your browser.");
            var window = locateButton.getScene().getWindow();
            javafx.event.EventHandler<javafx.stage.WindowEvent> onClose = event -> {
                if (locationRequest == request) cancelLocationRequest();
            };
            window.addEventHandler(javafx.stage.WindowEvent.WINDOW_HIDING, onClose);
            request.result().whenComplete((coordinates, failure) -> Platform.runLater(() -> {
                window.removeEventHandler(javafx.stage.WindowEvent.WINDOW_HIDING, onClose);
                if (locationRequest != request) return;
                locationRequest = null;
                locateButton.setText(deviceCoordinates == null ? "Locate me" : "Refresh location");
                if (failure == null) {
                    useDeviceLocation(coordinates);
                    returnToMap(window);
                    return;
                }
                Throwable cause = failure instanceof CompletionException ? failure.getCause() : failure;
                if (cause instanceof TimeoutException) {
                    showLocationStatus("Location request timed out. Select Locate me to try again.");
                } else {
                    showLocationStatus(cause.getMessage());
                    returnToMap(window);
                }
            }));
            Thread.ofVirtual().start(() -> {
                try {
                    Desktop.getDesktop().browse(request.page());
                } catch (IOException | RuntimeException failure) {
                    Platform.runLater(() -> {
                        if (locationRequest != request) return;
                        cancelLocationRequest();
                        showLocationStatus("Could not open your browser. You can use your saved address in Account.");
                    });
                }
            });
        } catch (IOException | RuntimeException failure) {
            cancelLocationRequest();
            showLocationStatus("Could not start the location request. You can use your saved address in Account.");
        }
    }

    private static void returnToMap(Window window) {
        if (!window.isShowing()) return;
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop desktop = Desktop.getDesktop();
                if (desktop.isSupported(Desktop.Action.APP_REQUEST_FOREGROUND)) {
                    desktop.requestForeground(true);
                }
            }
        } catch (UnsupportedOperationException | SecurityException unavailable) {
            // JavaFX can still raise the window through the desktop window manager.
        }
        if (window instanceof Stage stage) {
            stage.setIconified(false);
            stage.toFront();
        }
        window.requestFocus();
    }

    private void cancelLocationRequest() {
        DeviceLocationRequest request = locationRequest;
        locationRequest = null;
        if (request != null) request.close();
        locateButton.setText(deviceCoordinates == null ? "Locate me" : "Refresh location");
    }

    private void showLocationStatus(String message) {
        locateStatus.setText(message);
        locateStatus.setVisible(!message.isBlank());
        locateStatus.setManaged(locateStatus.isVisible());
    }

    private void useDeviceLocation(Coordinates coordinates) {
        deviceCoordinates = coordinates;
        departureCoordinates = deviceCoordinates;
        departureLookup++;
        locateButton.setText("Refresh location");
        showLocationStatus("Using your current location.");
        showDepartureOnMap();
        if (shelterMap) {
            Pages.loadDeviceDistances(deviceCoordinates, this::refreshShelterDistances);
            refreshShelterDistances();
        }
        if (routeEnd != null) loadSelectedRoute();
    }

    private void refreshShelterDistances() {
        model.Shelter selected = shelterList.getSelectionModel().getSelectedItem();
        if (selected == null) filterShelters();
        else updateShelterInfo(selected);
    }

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
        if (deviceCoordinates != null) return;
        departureCoordinates = null;
        int lookup = ++departureLookup;
        showDepartureOnMap();
        if (routeStart == null) return;
        Thread.ofVirtual().start(() -> {
            try {
                Coordinates coordinates = MapTools.getInstance().getCoordinates(routeStart);
                javafx.application.Platform.runLater(() -> {
                    if (lookup != departureLookup) return;
                    departureCoordinates = coordinates;
                    showDepartureOnMap();
                });
            } catch (IOException | IllegalStateException unavailable) {
                // A failed lookup must not place a dot at an unverified location.
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        });
    }

    private void showDepartureOnMap() {
        if (!mapReady) return;
        if (departureCoordinates == null) {
            webView.getEngine().executeScript("window.showDeparture(null)");
            return;
        }
        webView.getEngine().executeScript("window.showDeparture(["
                + departureCoordinates.getLatitude() + "," + departureCoordinates.getLongitude() + "], "
                + makeJavaScriptString(departureLabel()) + ")");
    }

    private String departureLabel() {
        if (deviceCoordinates != null) return "Your device location";
        Address saved = Pages.user() == null ? null : Address.fromString(Pages.user().getDepartureAddress());
        return java.util.Objects.equals(String.valueOf(saved), String.valueOf(routeStart))
                ? "Your saved starting address" : "University of South Carolina · default starting point";
    }

    @FXML
    private void initialize() {
        statusLabel.setText("Loading map…");
        locateButton.setDisable(true);
        webView.sceneProperty().addListener((observable, before, scene) -> {
            if (scene == null && locationRequest != null) cancelLocationRequest();
        });
        travelModeCombo.getItems().addAll("Drive", "Walk", "Bike");
        travelModeCombo.setValue("Drive");
        webView.getEngine().getLoadWorker().stateProperty().addListener(
                (observable, oldState, newState) -> {
                    if (newState == Worker.State.SUCCEEDED) {
                        JSObject window = (JSObject) webView.getEngine().executeScript("window");
                        window.setMember("javaMap", this);
                        mapReady = Boolean.TRUE.equals(webView.getEngine().executeScript("typeof L !== 'undefined'"));
                        if (mapReady) {
                            webView.getEngine().executeScript("createMap()");
                            locateButton.setDisable(false);
                            showDepartureOnMap();
                            showLocationsOnMap();
                            drawRouteOnMap();
                        } else {
                            mapUnavailable = true;
                            statusLabel.setText("Map could not load. Shelter details remain available in the list.");
                        }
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

        if (!shelterMap) statusLabel.setText("Loading locations…");
        java.util.List<MapLocation> pins = new ArrayList<>();
        int[] completed = {0};
        for (Address address : addresses) {
            Thread.ofVirtual().start(() -> {
                MapLocation pin = null;
                try {
                    pin = new MapLocation(address, MapTools.getInstance().getCoordinates(address));
                } catch (IOException | IllegalStateException unavailable) {
                    // Other pins can still appear independently.
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
                MapLocation result = pin;
                javafx.application.Platform.runLater(() -> {
                    if (result != null) {
                        pins.add(result);
                        locationsToShow = pins.toArray(MapLocation[]::new);
                        showLocationsOnMap();
                        drawRouteOnMap();
                    }
                    if (++completed[0] == addresses.length) {
                        if (shelterMap) {
                            shelterPinsLoaded = true;
                            updateShelterCount();
                        } else if (activeRoute == null) {
                            statusLabel.setText(pins.isEmpty() ? "Location pins unavailable."
                                    : pins.size() + (pins.size() == 1 ? " location" : " locations"));
                        }
                    }
                });
            });
        }
    }

    private void loadMapPage() {
        String mapPage = App.class // CHANGE: map.html is next to home.fxml, not in controllers/
                .getResource("map.html")
                .toExternalForm();

        webView.getEngine().load(mapPage);
    }

    private void showLocationsOnMap() {
        if (!mapReady || (locationsToShow == null && !shelterMap)) {
            return;
        }

        StringBuilder javascript = new StringBuilder(
                "window.showLocations(["
        );

        boolean first = true;
        if (locationsToShow != null) for (MapLocation location : locationsToShow) {
            String address = location.getAddress().toString();
            if (shelterMap && !visibleShelterAddresses.contains(address)) continue;
            if (selectedShelterAddress != null && !address.equals(selectedShelterAddress.toString())) continue;
            if (!first) javascript.append(",");
            first = false;
            javascript.append("{latitude: ").append(location.getCoordinates().getLatitude())
                    .append(", longitude: ").append(location.getCoordinates().getLongitude())
                    .append(", address: ").append(makeJavaScriptString(address)).append("}");
        }
        javascript.append("], ").append(shelterMap).append(");");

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
        if (!java.util.Objects.equals(String.valueOf(routeStart), String.valueOf(startingAddress))) {
            setRouteStart(startingAddress);
        }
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
        if ((routeStart != null || deviceCoordinates != null) && routeEnd != null) {
            loadSelectedRoute();
        }
    }

    private void loadSelectedRoute() {
        if (activeRoute != null) activeRoute.cancel();
        Address start = routeStart;
        Coordinates device = deviceCoordinates;
        Address end = routeEnd;
        if (!shelterMap) locationsToShow = null;
        routePointsToShow = null;
        if (mapReady) webView.getEngine().executeScript("window.clearRoute()");
        String mode = travelModeCombo.getValue();
        shelterTravelMode.setText(switch (mode) {
            case "Walk" -> "Walk time";
            case "Bike" -> "Bike time";
            default -> "Drive time";
        });
        setTravelValues("Loading…", "Loading…");
        if ((start == null && device == null) || end == null) {
            statusLabel.setText("A valid starting address and destination are required.");
            directionsText.setText("Directions unavailable.");
            setTravelValues("Unavailable", "Unavailable");
            return;
        }
        directionsText.setText("Loading directions…");
        String profile = "Walk".equals(mode) ? "foot-walking"
                : "Bike".equals(mode) ? "cycling-regular" : "driving-car";
        statusLabel.setText("Loading " + mode.toLowerCase() + " route...");
        routeDetailsLabel.setText((device == null ? routeStart : "Your device location") + "  →  " + routeEnd);

        Task<DrivingRoute> task = new Task<>() {
            @Override
            protected DrivingRoute call() throws Exception {
                MapTools maps = MapTools.getInstance();
                return device == null ? maps.getRouteForMode(start, end, profile)
                        : maps.getDeviceRoute(device, end, profile);
            }
        };

        activeRoute = task;
        task.setOnSucceeded(event -> {
            if (activeRoute != task) return;
            DrivingRoute route = task.getValue();
            departureCoordinates = route.getStartingLocation().getCoordinates();
            showDepartureOnMap();

            if (!shelterMap) locationsToShow = new MapLocation[]{route.getEndingLocation()};

            routePointsToShow = route.getRoutePoints();
            statusLabel.setText(mode + " route");
            showTravelEstimate(route.getDurationSeconds());
            java.util.List<String> steps = route.getInstructions();
            directionsText.setText(steps.isEmpty() ? "Turn-by-turn directions unavailable."
                    : java.util.stream.IntStream.range(0, steps.size())
                            .mapToObj(i -> (i + 1) + ". " + steps.get(i))
                            .collect(java.util.stream.Collectors.joining("\n\n")));

            showLocationsOnMap();
            drawRouteOnMap();
        });

        task.setOnFailed(event -> {
            if (activeRoute != task) return;
            statusLabel.setText(mode + " route could not load. Try another mode.");
            directionsText.setText("Directions unavailable. Check the connection and try again.");
            setTravelValues("Unavailable", "Unavailable");
        });

        Thread backgroundThread = new Thread(task);
        backgroundThread.setDaemon(true);
        backgroundThread.start();
    }

    private void showTravelEstimate(double durationSeconds) {
        if (!Double.isFinite(durationSeconds) || durationSeconds < 0) {
            setTravelValues("Unavailable", "Unavailable");
            return;
        }
        long minutes = Math.max(1, (long) Math.ceil(durationSeconds / 60));
        String duration = minutes < 60 ? minutes + " min"
                : minutes / 60 + " hr " + minutes % 60 + " min";
        java.time.ZonedDateTime now = java.time.ZonedDateTime.now();
        java.time.ZonedDateTime arrival = now.plusMinutes(minutes);
        String pattern = now.toLocalDate().equals(arrival.toLocalDate()) ? "h:mm a" : "MMM d, h:mm a";
        setTravelValues(duration, arrival.format(java.time.format.DateTimeFormatter.ofPattern(pattern)));
    }

    private void setTravelValues(String travelTime, String arrival) {
        shelterTravelTime.setText(travelTime);
        shelterArrival.setText(arrival);
    }

    private void drawRouteOnMap() {
        if (!mapReady || routePointsToShow == null) {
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

        javascript.append("], ").append(shelterMap).append(");");

        webView.getEngine().executeScript(javascript.toString());
    }

    /** Returns to the page that opened the shared map. */
    @FXML
    private void goBack() {
        Pages.go(backScene == null ? "rolehome" : backScene);
    }
}
