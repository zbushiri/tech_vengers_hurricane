package controllers;

import java.io.IOException;
import java.util.Comparator;
import java.util.List;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.layout.FlowPane;
import javafx.stage.Stage;
import location.Address;
import model.HurricaneReliefApp.RequestAction;
import model.AccountRole;
import model.AvailabilityStatus;
import model.BackgroundCheckStatus;
import model.EventStatus;
import model.HurricaneReliefApp;
import model.PriorityLevel;
import model.ReliefRequest;
import model.SafetyStatusType;
import model.Shelter;
import model.User;
import model.VolunteerProfile;
import techvengers_hurricane.App;

/**
 * Home dashboard for a logged-in resident or volunteer. Every tile, row and
 * button on the page opens a screen or performs an action.
 * @author nate sheffield
 * @author Team Tech-vengers
 */
public class RoleHomeController {
    /** How many requests the volunteer home lists before "View all requests". */
    private static final int REQUESTS_SHOWN = 4;

    @FXML private Label eyebrowLabel;
    @FXML private Label titleLabel;
    @FXML private VBox dashboard;
    @FXML private Button requestHelpButton;
    @FXML private ProfileCardController profileCardController;

    private final Label message = RequestCards.message();

    /**
     * Creates the controller; JavaFX calls this when loading the FXML.
     */
    public RoleHomeController() { }

    /**
     * Builds the dashboard for the signed-in user's role.
     */
    @FXML
    private void initialize() {
        Pages.current = "rolehome";
        Pages.configureRequestHelp(requestHelpButton);
        Platform.runLater(this::growWindow);
        User user = Pages.user();
        if (user == null) {
            titleLabel.setText("Home");
            dashboard.getChildren().add(Pages.label("No user is logged in.", "rh-muted"));
            return;
        }
        if (user.hasRole(AccountRole.VOLUNTEER)) {
            showVolunteer(user);
        } else {
            showResident(user);
        }
        Pages.fit(dashboard);
    }

    // ---------------------------------------------------------------- volunteer

    /**
     * Volunteer dashboard: stat tiles, most urgent open requests, current trip and account.
     * @param user the signed-in volunteer
     */
    private void showVolunteer(User user) {
        eyebrowLabel.setText("Resident requests ready for response");
        titleLabel.setText("Volunteer Home");

        VolunteerProfile me = user.getVolunteerProfile();
        List<ReliefRequest> open = Pages.app().getOpenRequestsForVolunteers();
        List<ReliefRequest> mine = Pages.app().getMyAssignments();
        long urgent = open.stream().filter(RoleHomeController::isUrgent).count();

        GridPane tiles = tiles(false,
                tile("REQUESTS", String.valueOf(open.size()),
                        urgent + " high priority", "View requests", Pages::goToVolunteerRequests),
                tile("MY ASSIGNMENTS", String.valueOf(mine.size()),
                        mine.size() == 1 ? "trip in progress" : "trips in progress",
                        "Open assignments", () -> Pages.go("myassignments")),
                tile("OPEN SHELTERS", String.valueOf(openShelters()),
                        "accepting residents", "Find shelters", () -> Pages.go("shelters")),
                statusTile(me, mine.isEmpty()));

        VBox left = urgentRequests(open, me != null && me.canClaimRequests(), !mine.isEmpty());
        VBox right = currentTrip(mine);
        dashboard.getChildren().addAll(tiles, message, columns(left, right));
    }

    /**
     * The status tile, with a button to switch between available and unavailable.
     * @param me the volunteer profile
     * @param noTrip true if the volunteer has no trip in progress
     * @return the tile
     */
    private VBox statusTile(VolunteerProfile me, boolean noTrip) {
        String text;
        String tone;
        String note;
        if (me == null || me.getBackgroundCheckStatus() != BackgroundCheckStatus.VERIFIED) {
            text = "Check pending";
            tone = "gold";
            note = "Background check not verified yet";
        } else if (me.getAvailabilityStatus() == AvailabilityStatus.ON_ASSIGNMENT) {
            text = "On assignment";
            tone = "blue";
            note = "Finish your trip to claim another";
        } else if (me.getAvailabilityStatus() == AvailabilityStatus.AVAILABLE) {
            text = "● Available";
            tone = "green";
            note = "You can claim requests";
        } else {
            text = "Unavailable";
            tone = "grey";
            note = "Go available to claim requests";
        }
        Button toggle = new Button(me != null && me.getAvailabilityStatus() == AvailabilityStatus.AVAILABLE
                ? "Go unavailable" : "Go available");
        toggle.getStyleClass().add("rh-btn-secondary");
        boolean onTrip = me != null && me.getAvailabilityStatus() == AvailabilityStatus.ON_ASSIGNMENT && !noTrip;
        toggle.setDisable(me == null || onTrip);
        toggle.setOnAction(e -> {
            AvailabilityStatus previous = me.getAvailabilityStatus();
            me.setAvailability(previous == AvailabilityStatus.AVAILABLE
                    ? AvailabilityStatus.UNAVAILABLE : AvailabilityStatus.AVAILABLE);
            if (Pages.save()) Pages.go("rolehome");
            else me.setAvailability(previous);
        });
        VBox tile = new VBox(6, Pages.label("MY STATUS", "rh-kicker"), Pages.pill(text, tone),
                Pages.label(note, "pg-small"), toggle);
        tile.getStyleClass().add("rh-stat");
        tile.setStyle("-fx-cursor: default;");
        return tile;
    }

    /**
     * Lists the most urgent open requests, high priority first.
     * @param open open requests, already sorted by urgency
     * @param canClaim whether the volunteer may claim right now
     * @param onTrip whether the volunteer already has a trip in progress
     * @return the card
     */
    private VBox urgentRequests(List<ReliefRequest> open, boolean canClaim, boolean onTrip) {
        Button all = new Button("View all requests");
        all.getStyleClass().add("rh-btn-secondary");
        all.setOnAction(e -> Pages.goToVolunteerRequests());
        boolean verified = Pages.app().isVerifiedVolunteer();
        all.setDisable(!verified);
        VBox card = Pages.card(header("Requests", null, all));
        card.setSpacing(12);

        if (!verified) {
            card.getChildren().add(Pages.label(
                    "Verification required. You can view resident requests once a verified volunteer approves your account.", "rh-note"));
            return card;
        }
        if (open.isEmpty()) {
            card.getChildren().add(Pages.label("Nothing is waiting right now. New requests will appear here.", "rh-muted"));
            return card;
        }
        if (!canClaim) {
            card.getChildren().add(Pages.label(onTrip
                    ? "You have a trip in progress. Finish it in My Assignments before claiming another request."
                    : "Go available in My status to claim requests.", "rh-note"));
        }
        for (ReliefRequest request : open.subList(0, Math.min(REQUESTS_SHOWN, open.size()))) {
            Button map = new Button("View on map");
            map.getStyleClass().add("rh-btn-secondary");
            map.setOnAction(e -> {
                try {
                    App.showRequestMap(request);
                } catch (IOException | IllegalArgumentException ex) {
                    map.setText("Map unavailable");
                }
            });
            Button claim = new Button("Claim request");
            claim.getStyleClass().add("rh-btn-primary");
            boolean busy = Pages.app().hasActiveAssignment();
            claim.setDisable(!canClaim || busy);
            claim.setOnAction(e -> {
                if (Pages.saveRequestAction(request, RequestAction.CLAIM, null)) {
                    Pages.go("myassignments");
                } else {
                    RequestCards.say(message, "That request could not be claimed. It may already be taken.");
                }
            });
            card.getChildren().add(requestRow(request, map, claim));
        }
        if (open.size() > REQUESTS_SHOWN) {
            Button more = new Button("+ " + (open.size() - REQUESTS_SHOWN) + " more open requests");
            more.getStyleClass().add("pg-text-button");
            more.setOnAction(e -> Pages.goToVolunteerRequests());
            card.getChildren().add(more);
        }
        return card;
    }

    /**
     * One compact request row.
     * @param request the request
     * @param actions actions for the row
     * @return the row
     */
    private static BorderPane requestRow(ReliefRequest request, Button... actions) {
        Label title = Pages.label(Pages.typeName(request.getType()), "pg-h3");
        FlowPane top = new FlowPane(8, 4, title, priorityPill(request));
        top.setAlignment(Pos.CENTER_LEFT);
        VBox text = new VBox(4, top,
                Pages.label(request.getLocation() + " · " + Pages.household(request), "rh-muted"),
                Pages.label(Pages.story(request), "pg-small"));
        text.setMinWidth(0);
        FlowPane buttons = new FlowPane(8, 6, actions);
        buttons.setAlignment(Pos.CENTER_RIGHT);
        buttons.setMinWidth(0);
        BorderPane row = new BorderPane(text);
        row.setMinWidth(0);
        buttons.prefWrapLengthProperty().bind(row.widthProperty().multiply(0.47));
        row.getStyleClass().add("rh-row");
        if (isUrgent(request)) row.getStyleClass().add("rh-row-urgent");

        // Put actions below the text when a card is too narrow to comfortably fit both.
        Runnable positionActions = () -> {
            if (row.getWidth() >= 700) {
                row.setBottom(null);
                row.setRight(buttons);
                BorderPane.setMargin(buttons, new javafx.geometry.Insets(0, 0, 0, 14));
            } else {
                row.setRight(null);
                row.setBottom(buttons);
                BorderPane.setMargin(buttons, new javafx.geometry.Insets(10, 0, 0, 0));
            }
        };
        row.widthProperty().addListener((observable, before, after) -> positionActions.run());
        positionActions.run();
        return row;
    }

    /**
     * The volunteer's current trip, or a prompt to claim one.
     * @param mine the volunteer's assignments
     * @return the card
     */
    private VBox currentTrip(List<ReliefRequest> mine) {
        if (mine.isEmpty()) {
            Button find = new Button("Browse open requests");
            find.getStyleClass().add("rh-btn-primary");
            find.setMaxWidth(Double.MAX_VALUE);
            find.setOnAction(e -> Pages.goToVolunteerRequests());
            VBox card = Pages.card(section("Current trip"),
                    Pages.label("No trip in progress", "rh-card-title"),
                    Pages.label("Claim a request to start helping a household.", "rh-muted"), find);
            card.getStyleClass().add("rh-trip");
            return card;
        }
        ReliefRequest trip = mine.get(0);
        Shelter shelter = Pages.shelter(trip.getDestinationShelterId());
        Button open = new Button("Go to my assignment");
        open.getStyleClass().add("rh-btn-primary");
        open.setMaxWidth(Double.MAX_VALUE);
        open.setOnAction(e -> Pages.go("myassignments"));
        FlowPane title = new FlowPane(8, 4, Pages.label(Pages.typeName(trip.getType()), "rh-card-title"),
                Pages.pill(Pages.statusName(trip.getStatus()), Pages.statusTone(trip.getStatus())));
        title.setAlignment(Pos.CENTER_LEFT);
        VBox card = Pages.card(section("Current trip"));
        try {
            card.getChildren().add(App.createRequestRoutePreview(trip));
        } catch (IOException e) {
            card.getChildren().add(Pages.label("Map preview unavailable", "rh-muted"));
        }
        card.getChildren().addAll(title, Pages.label(trip.getLocation(), "rh-muted"));
        if (trip.requiresShelterCheckIn()) {
            card.getChildren().add(Pages.label(shelter == null ? "Next: choose a shelter for this household."
                    : "Heading to " + shelter.getName(), "rh-value"));
        }
        card.getChildren().add(open);
        card.getStyleClass().add("rh-trip");
        return card;
    }

    // ---------------------------------------------------------------- resident

    /**
     * Resident dashboard with safety status, storm information, requests, and the nearest shelter.
     * @param user the signed-in resident
     */
    private void showResident(User user) {
        eyebrowLabel.setText("Emergency relief resources");
        titleLabel.setText("Resident Home");

        List<ReliefRequest> requests = Pages.app().getMyRequests();
        long active = requests.stream().filter(ReliefRequest::isOpen).count();

        GridPane tiles = tiles(true,
                tile("MY REQUESTS", String.valueOf(active), active == 1 ? "request open" : "requests open",
                        "View my requests", () -> Pages.go("myrequests")),
                tile("OPEN SHELTERS", String.valueOf(openShelters()), "accepting residents",
                        "Find shelters", () -> Pages.go("shelters")),
                safetyTile(user),
                stormTile());

        VBox left = myRequests(requests);
        dashboard.getChildren().addAll(tiles, message, columns(left, nearestShelterPanel()));
    }

    /**
     * Tile that shows the resident's safety status and lets them mark themselves safe.
     * @param user the resident
     * @return the tile
     */
    private VBox safetyTile(User user) {
        SafetyStatusType status = user.getSafetyStatus();
        boolean safe = status == SafetyStatusType.SAFE;
        Button mark = new Button(safe ? "Mark unsafe" : "Mark safe");
        mark.getStyleClass().add("rh-btn-secondary");
        mark.setOnAction(e -> {
            var previousTime = user.getSafetyStatusUpdatedAt();
            if (safe) Pages.app().markUnsafe();
            else Pages.app().markSafe();
            if (Pages.save()) Pages.go("rolehome");
            else {
                user.setSafetyStatus(status);
                user.setSafetyStatusUpdatedAt(previousTime);
            }
        });
        Label badge = switch (status) {
            case SAFE -> Pages.pill("Safe", "green");
            case UNSAFE -> Pages.pill("Unsafe", "alert");
            case UNKNOWN -> Pages.pill("Not reported", "gold");
        };
        VBox tile = new VBox(6, Pages.label("MY SAFETY", "rh-kicker"), badge, mark);
        VBox.setMargin(mark, new javafx.geometry.Insets(6, 0, 0, 0));
        tile.getStyleClass().add("rh-stat");
        tile.setStyle("-fx-cursor: default;");
        return tile;
    }

    private VBox stormTile() {
        var storm = Pages.app().getActiveHurricane();
        if (storm == null) {
            storm = Pages.app().getHurricanes().stream()
                    .filter(event -> event.getStatus() == EventStatus.MONITORING)
                    .findFirst().orElse(null);
        }

        HBox heading = new HBox(7, Pages.label("STORM STATUS", "rh-kicker"));
        heading.setAlignment(Pos.CENTER);
        VBox tile = new VBox(6, heading);
        if (storm == null) {
            tile.getChildren().add(Pages.label("No current storm listed", "rh-value"));
        } else {
            boolean active = storm.getStatus() == EventStatus.ACTIVE;
            heading.getChildren().add(Pages.pill(active ? "Active" : "Monitoring", active ? "alert" : "gold"));
            tile.getChildren().add(Pages.label(storm.getName(), "rh-value"));
            var areas = storm.getAffectedAreas();
            if (areas != null && !areas.isEmpty()) {
                tile.getChildren().add(Pages.label(String.join("\n", areas), "rh-muted"));
            }
        }
        tile.getStyleClass().add("rh-stat");
        tile.setStyle("-fx-cursor: default;");
        return tile;
    }

    /**
     * The resident's latest requests, each opening its details.
     * @param requests the resident's requests
     * @return the card
     */
    private VBox myRequests(List<ReliefRequest> requests) {
        Button all = new Button("View all");
        all.getStyleClass().add("rh-btn-secondary");
        all.setOnAction(e -> Pages.go("myrequests"));
        VBox card = Pages.card(header("My requests", null, all));
        card.setSpacing(12);
        if (requests.isEmpty()) {
            Button ask = new Button("Request help");
            ask.getStyleClass().add("rh-btn-primary");
            ask.setOnAction(e -> Pages.startRequest(ask));
            card.getChildren().addAll(Pages.label("You haven't asked for help yet. "
                    + "Ask for food, transportation, supplies or medical help.", "rh-muted"), ask);
            return card;
        }
        List<ReliefRequest> latest = requests.subList(Math.max(0, requests.size() - REQUESTS_SHOWN), requests.size());
        for (int i = latest.size() - 1; i >= 0; i--) {
            ReliefRequest request = latest.get(i);
            Button view = new Button("View details");
            view.getStyleClass().add("rh-btn-secondary");
            view.setOnAction(e -> {
                Pages.selectedRequest = request;
                Pages.go("requestdetails");
            });
            BorderPane row = requestRow(request, view);
            ((VBox) row.getCenter()).getChildren().add(1,
                    Pages.pill(Pages.statusName(request.getStatus()), Pages.statusTone(request.getStatus())));
            card.getChildren().add(row);
        }
        return card;
    }

    /**
     * Nearest open shelter, looked up off the UI thread.
     * @return the card
     */
    private StackPane nearestShelterPanel() {
        StackPane panel = new StackPane(nearestShelter());
        profileCardController.setOnProfileSaved(addressChanged -> {
            if (addressChanged) panel.getChildren().setAll(nearestShelter());
        });
        return panel;
    }

    private VBox nearestShelter() {
        Label heading = section("Nearest shelter");
        Label name = Pages.label("Finding the nearest shelter…", "rh-card-title");
        Label address = Pages.label("", "rh-muted");
        Button all = new Button("All shelters");
        all.getStyleClass().add("rh-btn-secondary");
        all.setMaxWidth(Double.MAX_VALUE);
        all.setOnAction(e -> Pages.go("shelters"));
        VBox card = Pages.card(heading, name, address, all);
        card.getStyleClass().add("rh-trip");

        List<Shelter> available = Pages.shelters().stream().filter(Pages::isOpen).toList();
        if (available.isEmpty()) {
            name.setText("No open shelters");
            return card;
        }

        Address home = Address.fromString(Pages.user().getAddress());
        Address origin = home != null && home.hasPostalFormat() ? home
                : Address.fromString(HurricaneReliefApp.DEFAULT_DEPARTURE_ADDRESS);
        Runnable showNearest = () -> {
            if (Pages.isLoadingDistances()) return;
            Shelter nearest = available.stream().filter(shelter -> Pages.miles(shelter) != null)
                    .min(Comparator.comparingDouble(shelter -> Pages.miles(shelter)))
                    .orElse(null);
            if (nearest == null) {
                name.setText("Shelter distances could not load");
                address.setText("Use All shelters to browse locations.");
                return;
            }
            if (available.stream().anyMatch(shelter -> Pages.miles(shelter) == null)) {
                heading.setText("Closest shelter with a driving distance");
            }
            showShelterPreview(card, heading, name, address, all, nearest, origin);
        };
        Pages.loadDistances(origin, showNearest);
        showNearest.run();
        return card;
    }

    private void showShelterPreview(VBox card, Label heading, Label name, Label address, Button all,
            Shelter shelter, Address origin) {
        name.setText(shelter.getName());
        address.setText(Pages.addressWithDistance(shelter));
        Button view = new Button("→");
        view.setAccessibleText("View shelter: " + shelter.getName());
        view.setTooltip(new javafx.scene.control.Tooltip("View shelter"));
        view.getStyleClass().add("rh-shelter-arrow");
        view.setOnAction(e -> Pages.goToShelter(shelter, origin));
        HBox title = new HBox(10, name, view);
        HBox.setHgrow(name, Priority.ALWAYS);
        name.setMaxWidth(Double.MAX_VALUE);
        title.setAlignment(Pos.CENTER_LEFT);

        FlowPane amenities = new FlowPane(6, 6);
        amenities.getChildren().add(Pages.shelterStatusPill(shelter));
        for (var accommodation : shelter.getAccommodations()) {
            amenities.getChildren().add(Pages.pill(Pages.accommodationName(accommodation), "grey"));
        }
        card.getChildren().setAll(heading);
        try {
            card.getChildren().add(App.createShelterRoutePreview(shelter, origin));
        } catch (IOException e) {
            card.getChildren().add(Pages.label("Map preview unavailable", "rh-muted"));
        }
        card.getChildren().addAll(title, address, amenities, all);
    }

    // ---------------------------------------------------------------- shared

    /**
     * A clickable stat tile.
     * @param kicker small heading
     * @param number big number
     * @param note text under the number
     * @param link link text
     * @param action what happens on click
     * @return the tile
     */
    private static VBox tile(String kicker, String number, String note, String link, Runnable action) {
        VBox tile = new VBox(2, Pages.label(kicker, "rh-kicker"), Pages.label(number, "rh-stat-number"),
                Pages.label(note, "pg-small"), Pages.label(link + "  →", "rh-stat-link"));
        ((Label) tile.getChildren().get(3)).setPadding(new javafx.geometry.Insets(6, 0, 0, 0));
        tile.getStyleClass().add("rh-stat");
        tile.setOnMouseClicked(e -> action.run());
        return tile;
    }

    /**
     * Arranges dashboard tiles in a responsive grid.
     * @param resident whether to use the resident dashboard layout
     * @param tiles the tiles
     * @return the row
     */
    private GridPane tiles(boolean resident, VBox... tiles) {
        GridPane grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(12);
        for (VBox tile : tiles) {
            tile.setMaxWidth(Double.MAX_VALUE);
            tile.setMinWidth(0);
            if (resident) {
                tile.setAlignment(Pos.CENTER);
                tile.getStyleClass().add("rh-resident-stat");
            }
        }
        if (resident) {
            for (int i = 0; i < 3; i++) tiles[i].getStyleClass().add("rh-resident-stat-compact");
        }
        Runnable arrange = () -> {
            int columns = dashboard.getWidth() >= 850 || dashboard.getWidth() == 0 ? 4 : 2;
            if (grid.getColumnConstraints().size() == columns) return;
            grid.getChildren().clear();
            grid.getColumnConstraints().clear();
            for (int i = 0; i < columns; i++) {
                ColumnConstraints column = new ColumnConstraints();
                column.setPercentWidth(100.0 / columns);
                grid.getColumnConstraints().add(column);
            }
            for (int i = 0; i < tiles.length; i++) grid.add(tiles[i], i % columns, i / columns);
        };
        dashboard.widthProperty().addListener((observable, before, after) -> arrange.run());
        arrange.run();
        return grid;
    }

    private GridPane columns(Node left, Node right) {
        GridPane grid = new GridPane();
        grid.setHgap(20);
        grid.setVgap(16);
        grid.add(left, 0, 0);
        grid.add(right, 1, 0);
        GridPane.setValignment(left, javafx.geometry.VPos.TOP);
        GridPane.setValignment(right, javafx.geometry.VPos.TOP);
        GridPane.setFillHeight(left, false);
        GridPane.setFillHeight(right, false);
        Runnable arrange = () -> {
            boolean stacked = dashboard.getWidth() > 0 && dashboard.getWidth() < 850;
            if (grid.getColumnConstraints().size() == (stacked ? 1 : 2)) return;
            ColumnConstraints wide = new ColumnConstraints();
            wide.setPercentWidth(stacked ? 100 : 64);
            grid.getColumnConstraints().setAll(wide);
            if (!stacked) {
                ColumnConstraints narrow = new ColumnConstraints();
                narrow.setPercentWidth(36);
                grid.getColumnConstraints().add(narrow);
            }
            GridPane.setColumnIndex(right, stacked ? 0 : 1);
            GridPane.setRowIndex(right, stacked ? 1 : 0);
        };
        dashboard.widthProperty().addListener((observable, before, after) -> arrange.run());
        arrange.run();
        return grid;
    }

    /**
     * Big section heading used at the top of every card.
     * @param text heading text
     * @return the heading label
     */
    private static Label section(String text) {
        return Pages.label(text, "rh-section");
    }

    /**
     * Card heading with a kicker, a title and a button on the right.
     * @param kicker section heading
     * @param title card title, or null for none
     * @param button button on the right
     * @return the heading row
     */
    private static HBox header(String kicker, String title, Button button) {
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        VBox heading = new VBox(2, section(kicker));
        if (title != null) heading.getChildren().add(Pages.label(title, "rh-card-title"));
        HBox row = new HBox(heading, gap, button);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    /**
     * Priority pill, red for high and critical.
     * @param request the request
     * @return the pill
     */
    private static Label priorityPill(ReliefRequest request) {
        PriorityLevel level = request.getPriority() == null ? PriorityLevel.MEDIUM : request.getPriority();
        String name = level.name().charAt(0) + level.name().substring(1).toLowerCase() + " priority";
        return Pages.pill(name, isUrgent(request) ? "alert" : level == PriorityLevel.MEDIUM ? "gold" : "grey");
    }

    /**
     * Checks for high or critical priority.
     * @param request the request
     * @return true if urgent
     */
    private static boolean isUrgent(ReliefRequest request) {
        return request.getPriority() == PriorityLevel.HIGH || request.getPriority() == PriorityLevel.CRITICAL;
    }

    /**
     * Counts shelters that are open.
     * @return number of open shelters
     */
    private static long openShelters() {
        return Pages.shelters().stream().filter(Pages::isOpen).count();
    }

    /**
     * Makes the window big enough for the sidebar layout.
     */
    private void growWindow() {
        if (titleLabel.getScene() == null) return;
        Stage stage = (Stage) titleLabel.getScene().getWindow();
        if (stage.getWidth() < 960) stage.setWidth(960);
        if (stage.getHeight() < 640) stage.setHeight(640);
    }
}
