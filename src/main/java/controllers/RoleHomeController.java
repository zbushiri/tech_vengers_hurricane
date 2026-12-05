package controllers;

import java.io.IOException;
import java.util.List;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import model.AccountRole;
import model.AvailabilityStatus;
import model.BackgroundCheckStatus;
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
    @FXML private Label badgeLabel;
    @FXML private VBox dashboard;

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
        showHeaderName(user);

        VolunteerProfile me = user.getVolunteerProfile();
        List<ReliefRequest> open = Pages.app().getOpenRequestsForVolunteers();
        List<ReliefRequest> mine = Pages.app().getMyAssignments();
        long urgent = open.stream().filter(RoleHomeController::isUrgent).count();

        HBox tiles = tiles(
                tile("REQUESTS", String.valueOf(open.size()),
                        urgent + " high priority", "View requests", () -> Pages.go("openrequests")),
                tile("MY ASSIGNMENTS", String.valueOf(mine.size()),
                        mine.size() == 1 ? "trip in progress" : "trips in progress",
                        "Open assignments", () -> Pages.go("myassignments")),
                tile("OPEN SHELTERS", String.valueOf(openShelters()),
                        "accepting residents", "Find shelters", () -> Pages.go("shelters")),
                statusTile(me, mine.isEmpty()));

        VBox left = urgentRequests(open, me != null && me.canClaimRequests(), !mine.isEmpty());
        VBox right = new VBox(20, currentTrip(mine), accountCard(user, "Volunteer"));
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
            me.setAvailability(me.getAvailabilityStatus() == AvailabilityStatus.AVAILABLE
                    ? AvailabilityStatus.UNAVAILABLE : AvailabilityStatus.AVAILABLE);
            Pages.save();
            Pages.go("rolehome");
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
        all.setOnAction(e -> Pages.go("openrequests"));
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
                    ? "You have a trip in progress. Finish it in My assignments before claiming another request."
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
            if (busy) claim.setText("Finish your active assignment first");
            claim.setOnAction(e -> {
                if (Pages.app().claimRequest(request.getRequestId()) && Pages.save()) {
                    Pages.go("myassignments");
                } else {
                    RequestCards.say(message, "That request could not be claimed. It may already be taken.");
                }
            });
            card.getChildren().add(requestRow(request, map, claim));
        }
        if (open.size() > REQUESTS_SHOWN) {
            Button more = new Button("+ " + (open.size() - REQUESTS_SHOWN) + " more in Open requests");
            more.getStyleClass().add("pg-text-button");
            more.setOnAction(e -> Pages.go("openrequests"));
            card.getChildren().add(more);
        }
        return card;
    }

    /**
     * One compact request row.
     * @param request the request
     * @param actions buttons on the right
     * @return the row
     */
    private static HBox requestRow(ReliefRequest request, Button... actions) {
        Label title = Pages.label(Pages.typeName(request.getType()), "pg-h3");
        HBox top = new HBox(10, title, priorityPill(request));
        top.setAlignment(Pos.CENTER_LEFT);
        VBox text = new VBox(3, top,
                Pages.label(request.getLocation() + " · " + Pages.household(request), "rh-muted"),
                Pages.label(Pages.story(request), "pg-small"));
        HBox.setHgrow(text, Priority.ALWAYS);
        HBox buttons = new HBox(8, actions);
        buttons.setAlignment(Pos.CENTER_RIGHT);
        buttons.setMinWidth(Region.USE_PREF_SIZE);
        HBox row = new HBox(16, text, buttons);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("rh-row");
        if (isUrgent(request)) row.getStyleClass().add("rh-row-urgent");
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
            find.setOnAction(e -> Pages.go("openrequests"));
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
        Button sheet = new Button("Trip sheet");
        sheet.getStyleClass().add("rh-btn-secondary");
        sheet.setMaxWidth(Double.MAX_VALUE);
        sheet.setOnAction(e -> Pages.go("tripsheet"));
        HBox title = new HBox(10, Pages.label(Pages.typeName(trip.getType()), "rh-card-title"),
                Pages.pill(Pages.statusName(trip.getStatus()), Pages.statusTone(trip.getStatus())));
        title.setAlignment(Pos.CENTER_LEFT);
        VBox card = Pages.card(section("Current trip"), title,
                Pages.label(trip.getLocation(), "rh-muted"),
                Pages.label(shelter == null ? "Next: choose a shelter for this household."
                        : "Heading to " + shelter.getName(), "rh-value"),
                open, sheet);
        card.getStyleClass().add("rh-trip");
        return card;
    }

    // ---------------------------------------------------------------- resident

    /**
     * Resident dashboard: stat tiles, my requests, nearest shelter and account.
     * @param user the signed-in resident
     */
    private void showResident(User user) {
        eyebrowLabel.setText("Emergency relief resources");
        titleLabel.setText("Resident Home");
        showHeaderName(user);

        List<ReliefRequest> requests = Pages.app().getMyRequests();
        long active = requests.stream().filter(ReliefRequest::isOpen).count();

        HBox tiles = tiles(
                tile("MY REQUESTS", String.valueOf(active), active == 1 ? "request open" : "requests open",
                        "View my requests", () -> Pages.go("myrequests")),
                tile("OPEN SHELTERS", String.valueOf(openShelters()), "accepting residents",
                        "Find shelters", () -> Pages.go("shelters")),
                safetyTile(user),
                helpTile());

        VBox left = myRequests(requests);
        VBox right = new VBox(20, nearestShelter(), accountCard(user, "Resident"));
        dashboard.getChildren().addAll(tiles, message, columns(left, right));
    }

    /**
     * Tile that shows the resident's safety status and lets them mark themselves safe.
     * @param user the resident
     * @return the tile
     */
    private VBox safetyTile(User user) {
        boolean safe = user.getSafetyStatus() == SafetyStatusType.SAFE;
        Button mark = new Button(safe ? "Marked safe" : "I'm safe");
        mark.getStyleClass().add("rh-btn-secondary");
        mark.setDisable(safe);
        mark.setOnAction(e -> {
            Pages.app().markSafe();
            Pages.save();
            Pages.go("rolehome");
        });
        VBox tile = new VBox(6, Pages.label("MY SAFETY", "rh-kicker"),
                Pages.pill(safe ? "● Safe" : "Not reported", safe ? "green" : "gold"),
                Pages.label(safe ? "Volunteers know you are safe" : "Let the network know you are safe", "pg-small"),
                mark);
        tile.getStyleClass().add("rh-stat");
        tile.setStyle("-fx-cursor: default;");
        return tile;
    }

    /**
     * Garnet tile that starts a new request.
     * @return the tile
     */
    private VBox helpTile() {
        Button ask = new Button("Request help");
        ask.getStyleClass().add("rh-btn-primary");
        ask.setOnAction(e -> {
            Pages.editing = false;
            Pages.go("requestform");
        });
        VBox tile = new VBox(6, Pages.label("NEED HELP?", "rh-kicker"),
                Pages.label("Food, rides, supplies or medical help", "rh-value"),
                Pages.label("A volunteer will be matched to you", "pg-small"), ask);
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
            ask.setOnAction(e -> {
                Pages.editing = false;
                Pages.go("requestform");
            });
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
            HBox row = requestRow(request, view);
            ((VBox) row.getChildren().get(0)).getChildren().add(1,
                    Pages.pill(Pages.statusName(request.getStatus()), Pages.statusTone(request.getStatus())));
            card.getChildren().add(row);
        }
        return card;
    }

    /**
     * Nearest open shelter, looked up off the UI thread.
     * @return the card
     */
    private VBox nearestShelter() {
        Label name = Pages.label("Finding the nearest shelter...", "rh-card-title");
        Label address = Pages.label("", "rh-muted");
        Button view = new Button("View shelter");
        view.getStyleClass().add("rh-btn-primary");
        view.setMaxWidth(Double.MAX_VALUE);
        view.setDisable(true);
        Button all = new Button("All shelters");
        all.getStyleClass().add("rh-btn-secondary");
        all.setMaxWidth(Double.MAX_VALUE);
        all.setOnAction(e -> Pages.go("shelters"));
        VBox card = Pages.card(section("Nearest shelter"), name, address,
                Pages.label("Confirm the shelter is open before traveling.", "pg-small"), view, all);
        card.getStyleClass().add("rh-trip");

        Thread lookup = new Thread(() -> {
            Shelter nearest = null;
            try {
                List<Shelter> shelters = Pages.app().findNearestShelters("", 0);
                if (shelters != null && !shelters.isEmpty()) nearest = shelters.get(0);
            } catch (RuntimeException e) {
                nearest = null;
            }
            Shelter found = nearest;
            Platform.runLater(() -> {
                name.setText(found == null ? "No shelter found nearby" : found.getName());
                boolean noAddress = Pages.user() == null || Pages.user().getAddress() == null
                        || Pages.user().getAddress().isBlank();
                address.setText(found != null ? found.getAddress()
                        : noAddress ? "Add your address in Account to find shelters near you."
                        : "Shelter distances could not load. Use All shelters to see the full list.");
                view.setDisable(found == null);
                view.setOnAction(e -> {
                    Pages.selectedShelter = found;
                    Pages.go("shelterdetails");
                });
            });
        });
        lookup.setDaemon(true);
        lookup.start();
        return card;
    }

    // ---------------------------------------------------------------- shared

    /**
     * Compact account card with an Edit account button.
     * @param user the signed-in user
     * @param type account type label
     * @return the card
     */
    private VBox accountCard(User user, String type) {
        GridPane facts = new GridPane();
        facts.setHgap(14);
        facts.setVgap(8);
        ColumnConstraints names = new ColumnConstraints(72);
        ColumnConstraints values = new ColumnConstraints();
        values.setHgrow(Priority.ALWAYS);
        facts.getColumnConstraints().addAll(names, values);
        String[][] rows = {
            {"Username", user.getUsername()},
            {"Email", blank(user.getEmail())},
            {"Phone", blank(user.getPhoneNumber())},
            {"Address", blank(user.getAddress())},
        };
        for (int i = 0; i < rows.length; i++) {
            facts.add(Pages.label(rows[i][0], "rh-muted"), 0, i);
            facts.add(Pages.label(rows[i][1], "rh-value"), 1, i);
        }
        Button edit = new Button("Edit account");
        edit.getStyleClass().add("rh-btn-secondary");
        edit.setOnAction(e -> Pages.go("account"));
        HBox title = new HBox(10, Pages.label("Welcome, " + user.getFirstName(), "rh-card-title"),
                Pages.pill(type, "red"));
        title.setAlignment(Pos.CENTER_LEFT);
        return Pages.card(section("Account"), title, facts, edit);
    }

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
     * Row of equal-width tiles.
     * @param tiles the tiles
     * @return the row
     */
    private static HBox tiles(VBox... tiles) {
        HBox row = new HBox(20, tiles);
        for (VBox tile : tiles) {
            HBox.setHgrow(tile, Priority.ALWAYS);
            tile.setMaxWidth(Double.MAX_VALUE);
            tile.setPrefWidth(0);
            tile.setMinWidth(150);
        }
        return row;
    }

    /**
     * Two columns: a wide one on the left and a narrow one on the right.
     * @param left left column
     * @param right right column
     * @return the grid
     */
    private static GridPane columns(Node left, Node right) {
        GridPane grid = new GridPane();
        grid.setHgap(20);
        ColumnConstraints wide = new ColumnConstraints();
        wide.setPercentWidth(64);
        ColumnConstraints narrow = new ColumnConstraints();
        narrow.setPercentWidth(36);
        grid.getColumnConstraints().addAll(wide, narrow);
        grid.add(left, 0, 0);
        grid.add(right, 1, 0);
        GridPane.setValignment(left, javafx.geometry.VPos.TOP);
        GridPane.setValignment(right, javafx.geometry.VPos.TOP);
        GridPane.setFillHeight(left, false);
        GridPane.setFillHeight(right, false);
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
     * Shows a dash for empty text.
     * @param text the text
     * @return the text or a dash
     */
    private static String blank(String text) {
        return text == null || text.isBlank() ? "—" : text;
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

    /**
     * Turns the top right header label into the plain bold name used on every other page.
     * @param user the logged-in user
     */
    private void showHeaderName(User user) {
        badgeLabel.setText(user.getFirstName() + " " + user.getLastName());
        badgeLabel.getStyleClass().setAll("label", "pg-name");
    }
}
