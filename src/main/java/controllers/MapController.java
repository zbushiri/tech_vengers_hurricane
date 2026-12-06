package controllers;
import java.awt.Desktop;
import java.io.IOException;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeoutException;
import java.util.ArrayList;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.concurrent.Task;
import javafx.concurrent.Worker;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.MenuButton;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.ToggleGroup;
import javafx.scene.shape.SVGPath;
import javafx.scene.control.Label; // CHANGE: for the status label
import javafx.scene.web.WebView;
import javafx.stage.Stage;
import javafx.stage.Window;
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
    private static final MapTileCache MAP_TILES = new MapTileCache();

    private static WebView preparedViewer;
    private static boolean viewerRequested;
    private WebView webView;
    @FXML
    private Label statusLabel; // CHANGE: shows loading/errors on screen
    @FXML
    private Label routeDetailsLabel;
    @FXML private javafx.scene.control.TextArea directionsText;
    private Task<DrivingRoute> activeRoute;
    @FXML private javafx.scene.control.ListView<model.Shelter> shelterList;
    @FXML private Button shelterFilterButton;
    @FXML private Label shelterCount;
    @FXML private Label shelterMapNotice;
    @FXML private Label shelterMapPlaceholder;
    @FXML private Button shelterViewToggle, shelterDetailsToggle;
    @FXML private SVGPath shelterViewArrow, shelterDetailsArrow;
    private final SimpleDoubleProperty drawerHeight = new SimpleDoubleProperty(0);
    private final SimpleDoubleProperty drawerWidth = new SimpleDoubleProperty(386);
    private final SimpleDoubleProperty drawerExpansion = new SimpleDoubleProperty(0);
    private Timeline drawerAnimation;
    @FXML private javafx.scene.layout.StackPane mapFrame, shelterSide, shelterDrawer;
    private boolean dashboardMap;
    private boolean fullShelterList;
    private boolean expandedShelterDetails;
    @FXML private javafx.scene.layout.Region shelterFilterChevron;
    @FXML private javafx.scene.layout.GridPane shelterFilterMenu;
    @FXML private javafx.scene.layout.VBox availabilityOptions, accommodationOptions;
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
    @FXML private Label mapTitle;
    @FXML private javafx.scene.layout.HBox toolbarTravel;
    @FXML private MenuButton toolbarMode, detailMode;
    private String travelMode = "Drive";
    @FXML private javafx.scene.layout.BorderPane mapRoot;
    @FXML private javafx.scene.control.SplitPane mapSplit;
    private Address selectedShelterAddress;
    @FXML private Button manageShelterButton;
    private boolean shelterMap;
    private boolean mapReady;

    public void showShelters(java.util.List<model.Shelter> shelters) {
        shelterMap = true;
        updateMapPlaceholder();
        mapRoot.getStyleClass().add("map-shelter-browser");
        fullShelterList = !dashboardMap;
        shelterViewToggle.setVisible(dashboardMap);
        shelterViewToggle.setManaged(dashboardMap);
        if (dashboardMap) configureShelterDrawer();
        else mapSplit.setDividerPositions(0.69);
        shelterMapNotice.managedProperty().bind(shelterMapNotice.textProperty().isNotEmpty());
        shelterMapNotice.visibleProperty().bind(shelterMapNotice.managedProperty());
        shelterMapNotice.visibleProperty().addListener((observable, before, visible) -> resizeShelterDrawer());
        shelterList.setPlaceholder(Pages.label("No shelters match these filters.", "map-empty-results"));
        toolbarTravel.setVisible(false);
        toolbarTravel.setManaged(false);
        detailMode.setVisible(true);
        detailMode.setManaged(true);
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
                setAccessibleText(null);
                if (empty || shelter == null) return;
                Label name = Pages.label(shelter.getName(), "map-shelter-name");
                Double drivingMiles = Pages.miles(shelter);
                String distance = drivingMiles == null
                        ? (Pages.isLoadingDistances() ? "Loading…" : "Distance unavailable")
                        : String.format("%.1f mi", drivingMiles);
                String status = Pages.shelterStatusPill(shelter).getText();
                var dot = new javafx.scene.layout.Region();
                dot.getStyleClass().addAll("map-status-dot", availabilityStyle(shelter));
                var details = new javafx.scene.layout.HBox(6, dot, Pages.label(status, "map-row-status"),
                        Pages.label("·", "map-shelter-distance"), Pages.label(distance, "map-shelter-distance"));
                details.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
                String services = shelter.getAccommodations().stream().map(Pages::accommodationName)
                        .collect(java.util.stream.Collectors.joining(" · "));
                var summary = new javafx.scene.layout.VBox(4, name, details);
                if (!services.isEmpty()) summary.getChildren().add(Pages.label(services, "map-row-services"));
                summary.setMinWidth(0);
                javafx.scene.layout.HBox.setHgrow(summary, javafx.scene.layout.Priority.ALWAYS);
                SVGPath cross = new SVGPath();
                cross.setContent("M 0 5 H 10 M 5 0 V 10");
                cross.getStyleClass().add("map-row-cross");
                var icon = new javafx.scene.layout.StackPane(cross);
                icon.getStyleClass().add("map-row-icon");
                SVGPath openDetails = new SVGPath();
                openDetails.setContent("M 0 0 L 4 4 L 0 8");
                openDetails.setMouseTransparent(true);
                openDetails.getStyleClass().add("map-shelter-chevron");
                var row = new javafx.scene.layout.HBox(10, icon, summary, openDetails);
                row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
                row.getStyleClass().add("map-shelter-row");
                row.setMinWidth(0);
                row.prefWidthProperty().bind(widthProperty().subtract(1));
                row.maxWidthProperty().bind(row.prefWidthProperty());
                setPrefWidth(0);
                setAccessibleText(shelter.getName() + ", " + status + ", " + distance
                        + (services.isEmpty() ? "" : ", " + services));
                setGraphic(row);
            }
        });
        mapShelters = java.util.List.copyOf(shelters);
        for (ShelterFilter filter : ShelterFilter.values()) {
            javafx.scene.control.CheckBox option = new javafx.scene.control.CheckBox(filter.toString());
            option.setMaxWidth(Double.MAX_VALUE);
            option.setWrapText(true);
            option.getStyleClass().add("map-filter-option");
            option.setOnAction(event -> {
                if (option.isSelected()) shelterFilters.add(filter);
                else shelterFilters.remove(filter);
                setFilterExpanded(true);
                filterShelters();
            });
            (filter.status != null ? availabilityOptions : accommodationOptions).getChildren().add(option);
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
        int count = shelterFilters.size();
        String selection = count == 1 ? "1 filter" : count + " filters";
        shelterFilterButton.setText(count == 0 ? "Filters" : selection);
        shelterFilterButton.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("expanded"), expanded);
        shelterFilterChevron.setRotate(expanded ? 180 : 0);
        resizeShelterDrawer();
        shelterFilterButton.setAccessibleText("Filter shelters, " + selection + " selected"
                + (expanded ? ", expanded" : ", collapsed"));
    }

    private void filterShelters() {
        java.util.List<model.Shelter> matches = mapShelters.stream()
                .filter(this::matchesShelterFilters)
                .sorted(java.util.Comparator.comparing(Pages::miles, java.util.Comparator.nullsLast(Double::compareTo))
                        .thenComparing(model.Shelter::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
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

    private void updateMapPlaceholder() {
        shelterMapPlaceholder.setVisible(shelterMap && !mapReady);
        shelterMapPlaceholder.setManaged(shelterMapPlaceholder.isVisible());
        shelterMapPlaceholder.setText(mapUnavailable ? "Map unavailable" : "Loading map…");
    }

    private void updateShelterCount() {
        if (shelterList.getSelectionModel().getSelectedItem() != null) return;
        int count = shelterList.getItems().size();
        shelterCount.setText(count + (count == 1 ? " location" : " locations"));
        shelterMapNotice.setText(mapUnavailable ? "Map unavailable. You can still browse shelters." : "");
        if (mapUnavailable || !shelterPinsLoaded) return;
        java.util.Set<String> pinned = new java.util.HashSet<>();
        if (locationsToShow != null) {
            for (MapLocation pin : locationsToShow) pinned.add(pin.getAddress().toString());
        }
        long missing = shelterList.getItems().stream()
                .map(item -> Address.fromString(item.getAddress()))
                .filter(address -> address == null || !pinned.contains(address.toString())).count();
        if (missing > 0) shelterMapNotice.setText(missing == 1
                ? "1 shelter could not be mapped." : missing + " shelters could not be mapped.");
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
        int beds = shelter.getAvailableSpaces();
        shelterBeds.setText(beds + (beds == 1 ? " bed available" : " beds available"));
        shelterServices.getChildren().clear();
        for (model.Accommodation service : shelter.getAccommodations()) {
            shelterServices.getChildren().add(Pages.label(Pages.accommodationName(service), "map-service"));
        }
        if (shelterServices.getChildren().isEmpty()) {
            shelterServices.getChildren().add(Pages.label("No accommodations listed", "map-shelter-caption"));
        }
        boolean canManage = Pages.app().getManagedShelters().contains(shelter);
        manageShelterButton.setVisible(canManage);
        manageShelterButton.setManaged(canManage);
        manageShelterButton.setOnAction(event -> {
            ShelterDetailsController.showManagementPopup(manageShelterButton, shelter);
            updateShelterInfo(shelter);
        });
    }
    private void configureShelterDrawer() {
        shelterSide.getChildren().removeAll(shelterBrowse, shelterDetails);
        shelterDrawer.getChildren().setAll(shelterBrowse, shelterDetails);
        mapSplit.getItems().remove(shelterSide);
        shelterDrawer.setVisible(true);
        shelterDrawer.setManaged(true);
        shelterDrawer.maxWidthProperty().bind(drawerWidth);
        shelterDrawer.maxHeightProperty().bind(Bindings.createDoubleBinding(() -> {
            double available = Math.max(0, mapFrame.getHeight() - 44);
            double compactHeight = Math.min(drawerHeight.get(), available);
            return compactHeight + (available - compactHeight) * drawerExpansion.get();
        }, drawerHeight, drawerExpansion, mapFrame.heightProperty()));
    }

    private void showShelterPanel(boolean selected) {
        shelterBrowse.setVisible(!selected);
        shelterBrowse.setManaged(!selected);
        shelterDetails.setVisible(selected);
        shelterDetails.setManaged(selected);
        if (selected) shelterDetailsScroll.setVvalue(0);
        if (!dashboardMap) return;

        expandedShelterDetails = false;
        shelterDetailsToggle.setVisible(selected && !fullShelterList);
        shelterDetailsToggle.setManaged(shelterDetailsToggle.isVisible());
        describeDrawerToggle(shelterViewToggle, shelterViewArrow, fullShelterList, "nearby shelters");
        describeDrawerToggle(shelterDetailsToggle, shelterDetailsArrow, expandedShelterDetails, "shelter details");
        resizeShelterDrawer();
    }

    private static void describeDrawerToggle(Button button, SVGPath arrow, boolean expanded, String section) {
        String hint = (expanded ? "Collapse " : "Expand ") + section;
        button.setTooltip(new javafx.scene.control.Tooltip(hint));
        button.setAccessibleText(hint);
        arrow.setRotate(expanded ? 180 : 0);
    }

    @FXML
    private void toggleShelterDetails() {
        expandedShelterDetails = !expandedShelterDetails;
        describeDrawerToggle(shelterDetailsToggle, shelterDetailsArrow, expandedShelterDetails, "shelter details");
        resizeShelterDrawer();
    }

    private void resizeShelterDrawer() {
        if (!dashboardMap) return;
        boolean detailsVisible = shelterDetails.isVisible();
        double height = detailsVisible ? 380 : 220;
        if (!detailsVisible && shelterFilterMenu.isVisible()) height += 138;
        if (!detailsVisible && shelterMapNotice.isVisible()) height += 44;
        double width = detailsVisible ? 408 : fullShelterList ? 402 : 386;
        double expansion = fullShelterList || expandedShelterDetails ? 1 : 0;
        if (drawerAnimation != null) drawerAnimation.stop();
        if (mapFrame.getHeight() <= 0 || drawerHeight.get() == 0) {
            drawerHeight.set(height);
            drawerWidth.set(width);
            drawerExpansion.set(expansion);
            updateDrawerMapInset();
            return;
        }
        drawerAnimation = new Timeline(new KeyFrame(Duration.millis(240),
                new KeyValue(drawerHeight, height, Interpolator.EASE_BOTH),
                new KeyValue(drawerWidth, width, Interpolator.EASE_BOTH),
                new KeyValue(drawerExpansion, expansion, Interpolator.EASE_BOTH)));
        drawerAnimation.setOnFinished(event -> updateDrawerMapInset());
        drawerAnimation.play();
    }

    private void updateDrawerMapInset() {
        if (!dashboardMap || !mapReady) return;
        boolean inset = fullShelterList || shelterDetails.isVisible();
        webView.getEngine().executeScript("window.setDrawerInset(" + (inset ? drawerWidth.get() + 16 : 0) + ")");
    }

    @FXML
    private void toggleShelterView() {
        fullShelterList = !fullShelterList;
        showShelterPanel(false);
        shelterViewToggle.requestFocus();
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
    private Button backButton;
    @FXML
    private Button locateButton;
    @FXML private Label locateStatus;
    private DeviceLocationRequest locationRequest;
    private MapLocation[] locationsToShow;
    private boolean shelterPinsLoaded;
    private boolean mapUnavailable;
    private ArrayList<Coordinates> routePointsToShow;
    private Runnable backAction = () -> Pages.go("rolehome");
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
        backAction = () -> Pages.go(backScene == null ? "rolehome" : backScene);
    }

    public void setBackAction(Runnable backAction) {
        this.backAction = backAction;
    }

    /**
     * Hides the Back button when the map is shown inside another page.
     */
    public void hideBackButton() {
        backButton.setVisible(false);
        backButton.setManaged(false);
    }

    void useDashboardHeader(javafx.scene.layout.HBox locationAction) {
        dashboardMap = true;
        hideBackButton();
        mapTitle.setVisible(false);
        mapTitle.setManaged(false);
        ((javafx.scene.layout.HBox) locateButton.getParent()).getChildren().remove(locateButton);
        locationAction.getChildren().add(locateButton);
        locateButton.getStyleClass().add("map-locate");
        SVGPath pointer = new SVGPath();
        pointer.setContent("M 0 5 L 12 0 L 7 12 L 5 7 Z");
        pointer.getStyleClass().add("map-locate-pointer");
        locateButton.setGraphic(pointer);
        var toolbar = mapRoot.getTop();
        toolbar.visibleProperty().bind(locateStatus.visibleProperty());
        toolbar.managedProperty().bind(toolbar.visibleProperty());
        statusLabel.setVisible(false);
        statusLabel.setManaged(false);
    }

    private final javafx.beans.property.StringProperty routeDistance =
            new javafx.beans.property.SimpleStringProperty("—");

    public enum PreviewLayout { SUMMARY, ESTIMATES_BELOW, ESTIMATES_RIGHT }

    public void showRoutePreview(Address origin, Address destination, PreviewLayout layout) {
        boolean showEstimates = layout != PreviewLayout.SUMMARY;
        mapSplit.getItems().clear();
        mapFrame.getChildren().remove(webView);
        webView.setMinSize(0, 0);
        webView.setPrefSize(240, layout == PreviewLayout.ESTIMATES_RIGHT ? 114 : 142);
        if (showEstimates) {
            var frame = new javafx.scene.layout.StackPane(webView);
            frame.setMinSize(0, 0);
            frame.getStyleClass().add("map-preview-frame");
            var corners = new javafx.scene.shape.Rectangle();
            corners.setArcWidth(16);
            corners.setArcHeight(16);
            corners.widthProperty().bind(frame.widthProperty());
            corners.heightProperty().bind(frame.heightProperty());
            frame.setClip(corners);
            mapRoot.setCenter(frame);
            mapRoot.getStyleClass().add("map-preview-with-metrics");
        } else {
            mapRoot.setCenter(webView);
        }
        Label summary = Pages.label("", "pg-small");
        summary.textProperty().bind(javafx.beans.binding.Bindings.createStringBinding(() -> {
            if (mapUnavailable) return "Map could not load. Use the destination address to plan your route.";
            String minutes = shelterTravelTime.getText();
            if ("Unavailable".equals(minutes)) return statusLabel.getText();
            if (showEstimates) return "";
            String directions = directionsText.getText();
            if (directions.startsWith("Loading")) return directions;
            return minutes + " drive · " + directions.lines().findFirst().orElse("")
                    .replaceFirst("^1\\. ", "");
        }, shelterTravelTime.textProperty(), directionsText.textProperty(), statusLabel.textProperty()));
        javafx.scene.layout.VBox footer = new javafx.scene.layout.VBox(summary);
        footer.getStyleClass().add("map-preview-summary");
        mapRoot.setTop(null);
        mapRoot.setBottom(footer);
        mapRoot.setMinSize(0, 0);
        if (showEstimates) {
            var metrics = new javafx.scene.layout.GridPane();
            metrics.getStyleClass().add("map-preview-metrics");
            var readings = java.util.List.of(previewMetric("Drive time", shelterTravelTime.textProperty()),
                    previewMetric("ETA", shelterArrival.textProperty()), previewMetric("Distance", routeDistance));
            if (layout == PreviewLayout.ESTIMATES_RIGHT) {
                for (int i = 0; i < readings.size(); i++) {
                    var row = new javafx.scene.layout.RowConstraints();
                    row.setPercentHeight(100.0 / readings.size());
                    metrics.getRowConstraints().add(row);
                    var tile = readings.get(i);
                    if (i > 0) tile.getStyleClass().add("map-preview-metric-divider");
                    metrics.add(tile, 0, i);
                }
                var column = new javafx.scene.layout.ColumnConstraints();
                column.setPercentWidth(100);
                metrics.getColumnConstraints().add(column);
                metrics.setPrefWidth(104);
                metrics.setMinWidth(96);
                metrics.getStyleClass().add("map-preview-side-metrics");
                javafx.scene.layout.BorderPane.setMargin(metrics, new javafx.geometry.Insets(0, 0, 0, 8));
                var map = mapRoot.getCenter();
                mapRoot.setCenter(null);
                mapRoot.setBottom(null);
                var mapAndStatus = new javafx.scene.layout.BorderPane(map, null, null, footer, null);
                mapAndStatus.setMinSize(0, 0);
                mapRoot.setCenter(mapAndStatus);
                mapRoot.setRight(metrics);
                mapRoot.setMaxHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
            } else {
                for (int i = 0; i < readings.size(); i++) {
                    var column = new javafx.scene.layout.ColumnConstraints();
                    column.setPercentWidth(100.0 / readings.size());
                    metrics.getColumnConstraints().add(column);
                    var tile = readings.get(i);
                    if (i > 0) tile.getStyleClass().add("map-preview-metric-divider");
                    metrics.add(tile, i, 0);
                }
                metrics.getStyleClass().add("map-preview-bottom-metrics");
                footer.setSpacing(6);
                footer.getChildren().addFirst(metrics);
                mapRoot.setMaxHeight(Double.MAX_VALUE);
            }
            summary.managedProperty().bind(summary.textProperty().isNotEmpty());
            summary.visibleProperty().bind(summary.managedProperty());
            if (layout == PreviewLayout.ESTIMATES_RIGHT) footer.managedProperty().bind(summary.visibleProperty());
            mapRoot.setPrefSize(240, layout == PreviewLayout.ESTIMATES_RIGHT
                    ? 142 : javafx.scene.layout.Region.USE_COMPUTED_SIZE);
        } else {
            mapRoot.setPrefSize(240, 182);
            mapRoot.setMaxHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        }
        showRouteOnMap(origin, destination);
    }

    private static javafx.scene.layout.VBox previewMetric(String caption, javafx.beans.value.ObservableValue<String> value) {
        Label reading = Pages.label("", "map-preview-value");
        reading.textProperty().bind(value);
        var tile = new javafx.scene.layout.VBox(3, Pages.label(caption, "map-preview-caption"), reading);
        tile.setMinWidth(0);
        tile.getStyleClass().add("map-preview-metric");
        return tile;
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

    /** Starts loading the map document before a map view is first opened. */
    public static void prepareMapViewer() {
        if (viewerRequested || preparedViewer != null) return;
        preparedViewer = new WebView();
        preparedViewer.getEngine().load(mapPage());
    }

    @FXML
    private void initialize() {
        viewerRequested = true;
        boolean usePrepared = preparedViewer != null
                && (preparedViewer.getEngine().getLoadWorker().isRunning()
                    || (preparedViewer.getEngine().getLoadWorker().getState() == Worker.State.SUCCEEDED
                        && Boolean.TRUE.equals(preparedViewer.getEngine().executeScript("typeof L !== 'undefined'"))));
        webView = usePrepared ? preparedViewer : new WebView();
        preparedViewer = null;
        webView.setId("webView");
        mapFrame.getChildren().add(0, webView);
        statusLabel.setText("Loading map…");
        locateButton.setDisable(true);
        webView.sceneProperty().addListener((observable, before, scene) -> {
            if (scene == null && locationRequest != null) cancelLocationRequest();
        });
        for (MenuButton menu : java.util.List.of(toolbarMode, detailMode)) {
            ToggleGroup modes = new ToggleGroup();
            for (String mode : java.util.List.of("Drive", "Walk", "Bike")) {
                RadioMenuItem option = new RadioMenuItem(travelModeLabel(mode));
                option.setToggleGroup(modes);
                option.setUserData(mode);
                option.setOnAction(event -> {
                    if (!mode.equals(travelMode)) {
                        setTravelMode(mode);
                        if (routeEnd != null) loadSelectedRoute();
                    }
                });
                menu.getItems().add(option);
            }
        }
        setTravelMode(travelMode);
        var load = webView.getEngine().getLoadWorker();
        load.stateProperty().addListener((observable, before, state) -> mapPageStateChanged(state));
        if (usePrepared) mapPageStateChanged(load.getState());
        else webView.getEngine().load(mapPage());
    }

    private void mapPageStateChanged(Worker.State state) {
        if (state == Worker.State.SUCCEEDED) {
            JSObject window = (JSObject) webView.getEngine().executeScript("window");
            window.setMember("javaMap", this);
            mapReady = Boolean.TRUE.equals(webView.getEngine().executeScript("typeof L !== 'undefined'"));
            if (mapReady) {
                webView.getEngine().executeScript("createMap()");
                locateButton.setDisable(false);
                showDepartureOnMap();
                showLocationsOnMap();
                drawRouteOnMap();
                updateMapPlaceholder();
                updateDrawerMapInset();
                return;
            }
        } else if (state != Worker.State.FAILED) {
            return;
        }
        mapUnavailable = true;
        statusLabel.setText("Map could not load.");
        updateMapPlaceholder();
        if (shelterMap) updateShelterCount();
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

    /** Returns a map tile that an open map already recolored. */
    public String getRenderedMapTile(String url) {
        return MAP_TILES.get(url);
    }

    /** Shares a finished tile with the other map views in this app session. */
    public void rememberRenderedMapTile(String url, String image) {
        MAP_TILES.put(url, image);
    }

    private static String mapPage() {
        return App.class.getResource("map.html").toExternalForm();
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
        setTravelMode(mode);
        loadSelectedRoute();
    }

    private static String travelModeLabel(String mode) {
        return switch (mode) {
            case "Walk" -> "Walking";
            case "Bike" -> "Cycling";
            default -> "Driving";
        };
    }

    private void setTravelMode(String mode) {
        travelMode = mode;
        for (MenuButton menu : java.util.List.of(toolbarMode, detailMode)) {
            menu.setText(travelModeLabel(mode));
            menu.setAccessibleText("Travel mode: " + menu.getText());
            for (var item : menu.getItems()) {
                if (item instanceof RadioMenuItem option) option.setSelected(mode.equals(option.getUserData()));
            }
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
        String mode = travelMode;
        shelterTravelMode.setText(switch (mode) {
            case "Walk" -> "Walk time";
            case "Bike" -> "Bike time";
            default -> "Drive time";
        });
        setTravelValues("Loading…", "Loading…");
        routeDistance.set("—");
        if (end == null || !end.hasPostalFormat() || (device == null && (start == null || !start.hasPostalFormat()))) {
            statusLabel.setText(end == null || !end.hasPostalFormat()
                    ? "The destination needs a valid street address." : "A valid starting address is required.");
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
            double meters = route.getDistanceMeters();
            if (Double.isFinite(meters) && meters >= 0) {
                routeDistance.set(String.format("%.1f mi", meters / model.ShelterList.METERS_PER_MILE));
            }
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
            Throwable failure = task.getException();
            boolean missingKey = failure instanceof IllegalStateException
                    && failure.getMessage() != null && failure.getMessage().contains("HURRICANE_API");
            statusLabel.setText(missingKey ? "The mapping service is not configured."
                    : mode + " route could not load. Check the connection and try again.");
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
        backAction.run();
    }
}
