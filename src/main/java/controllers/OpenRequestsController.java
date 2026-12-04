package controllers;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import location.Address;
import location.Coordinates;
import location.MapTools;
import model.ReliefRequest;
import model.VolunteerProfile;
import techvengers_hurricane.App;

/**
 * Volunteer list of open resident requests that can be reviewed and claimed.
 * A volunteer with an active assignment sees a red notice and cannot claim until it is complete.
 * @author nate sheffield
 */
public class OpenRequestsController extends PageController {
    /** Red notice shown when the volunteer must finish an active assignment first. */
    static final String ACTIVE_ASSIGNMENT_NOTICE =
            "You can't claim a new request until you complete your active assignment. Finish it in My assignments first.";

    private final VBox list = new VBox(18);
    private final Label activeNotice = Pages.label(ACTIVE_ASSIGNMENT_NOTICE, "pg-claim-locked");
    private final Label message = RequestCards.message();
    private final Map<UUID, Double> milesAway = new HashMap<>();
    private boolean distancesLoaded;

    /**
     * Creates the controller; JavaFX calls this when loading the FXML.
     */
    public OpenRequestsController() { }

    /**
     * Builds the page.
     */
    @Override
    protected void build() {
        eyebrowLabel.setText("Resident requests ready for response");
        body.getChildren().addAll(activeNotice, message, list);
        refresh();
        loadDistances();
    }

    /**
     * Redraws the summary and request cards.
     */
    private void refresh() {
        draw();
        Pages.fit(list);
    }

    /**
     * Builds the summary and cards.
     * Claim buttons are turned off while the volunteer has an active assignment.
     */
    private void draw() {
        list.getChildren().clear();
        boolean busy = Pages.app().hasActiveAssignment();
        activeNotice.setVisible(busy);
        activeNotice.setManaged(busy);
        List<ReliefRequest> open = new ArrayList<>(Pages.app().getOpenRequestsForVolunteers());
        open.sort(Comparator.comparing(request -> milesAway.getOrDefault(
                request.getRequestId(), Double.MAX_VALUE)));
        VolunteerProfile me = Pages.user() == null ? null : Pages.user().getVolunteerProfile();
        boolean available = me != null && me.canClaimRequests();
        list.getChildren().add(RequestCards.summary(
                open.isEmpty() ? "No resident requests available"
                        : open.size() + (open.size() == 1 ? " resident request available" : " resident requests available"),
                distancesLoaded ? "Closest requests are shown first" : "Finding distances from your location...",
                busy ? Pages.pill("Active assignment in progress", "alert") :
                Pages.pill(available ? "● Available for assignments" : "Not available to claim", available ? "green" : "gold")));
        if (open.isEmpty()) {
            list.getChildren().add(RequestCards.empty("Nothing waiting right now",
                    "When a resident submits a request, it will appear here for review.", null));
            return;
        }
        for (ReliefRequest request : open) {
            Label distance = Pages.label(distanceText(request), "rh-value");
            Button map = new Button("View route on map");
            map.getStyleClass().add("rh-btn-secondary");
            map.setOnAction(e -> openMap(request, map));

            Button claim = new Button("Claim request");
            claim.getStyleClass().add("rh-btn-primary");
            claim.setDisable(busy);
            claim.setOnAction(e -> {
                if (Pages.app().claimRequest(request.getRequestId())) {
                    if (Pages.save()) {
                        RequestCards.say(message, "Request claimed. Find it in My assignments to choose a shelter.");
                    }
                } else if (!Pages.app().hasActiveAssignment()) {
                    RequestCards.say(message, "You must be available and have a verified background check to claim requests.");
                }
                refresh();
            });
            list.getChildren().add(RequestCards.card(request, "Resident submitted",
                    new javafx.scene.Node[] {distance}, map, claim));
        }
    }

    /** Loads straight-line distances without freezing the screen. */
    private void loadDistances() {
        Thread lookup = new Thread(() -> {
            Address start = Address.fromString(Pages.user().getDepartureAddress());
            if (start == null) start = Address.fromString("1400 Greene Street, Columbia, SC 29208");
            try {
                Coordinates from = MapTools.getInstance().getCoordinates(start);
                for (ReliefRequest request : Pages.app().getOpenRequestsForVolunteers()) {
                    Address destination = Address.fromString(request.getLocation());
                    if (destination != null) {
                        Coordinates to = MapTools.getInstance().getCoordinates(destination);
                        milesAway.put(request.getRequestId(), distanceInMiles(from, to));
                    }
                }
            } catch (Exception ignored) {
                // The request list still works when the map service is unavailable.
            }
            distancesLoaded = true;
            Platform.runLater(this::refresh);
        });
        lookup.setDaemon(true);
        lookup.start();
    }

    /** Returns a short distance label for one request. */
    private String distanceText(ReliefRequest request) {
        Double miles = milesAway.get(request.getRequestId());
        return miles == null ? "Distance unavailable" : String.format("About %.1f miles from you", miles);
    }

    /** Opens the route screen for a request. */
    private void openMap(ReliefRequest request, Button button) {
        try {
            App.showRequestMap(request);
        } catch (IOException | IllegalArgumentException exception) {
            button.setText("Map unavailable");
        }
    }

    /** Calculates the straight-line distance between two map points. */
    private static double distanceInMiles(Coordinates first, Coordinates second) {
        double latitude = Math.toRadians(second.getLatitude() - first.getLatitude());
        double longitude = Math.toRadians(second.getLongitude() - first.getLongitude());
        double a = Math.sin(latitude / 2) * Math.sin(latitude / 2)
                + Math.cos(Math.toRadians(first.getLatitude()))
                * Math.cos(Math.toRadians(second.getLatitude()))
                * Math.sin(longitude / 2) * Math.sin(longitude / 2);
        return 3958.8 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
