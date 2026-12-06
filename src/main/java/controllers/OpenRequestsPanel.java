package controllers;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import javafx.geometry.Pos;
import javafx.scene.layout.FlowPane;
import java.util.UUID;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import location.Address;
import location.Coordinates;
import location.MapTools;
import model.HurricaneReliefApp.RequestAction;
import model.ReliefRequest;
import model.VolunteerProfile;
import techvengers_hurricane.App;

/**
 * Volunteer list of open resident requests that can be reviewed and claimed.
 * A volunteer with an active assignment sees a red notice and cannot claim until it is complete.
 * @author nate sheffield
 */
final class OpenRequestsPanel extends VBox {
    /** Red notice shown when the volunteer must finish an active assignment first. */
    private static final String ACTIVE_ASSIGNMENT_NOTICE =
            "Complete your current assignment before claiming another request.";

    private final VBox list = new VBox(12);
    private final Set<UUID> expanded = new HashSet<>();
    private final Label activeNotice = Pages.label(ACTIVE_ASSIGNMENT_NOTICE, "pg-claim-locked");
    private final Label message;
    private final Runnable onClaimed;
    private final Map<UUID, Double> milesAway = new HashMap<>();
    private boolean distancesLoaded;
    private boolean distancesStarted;
    private final ScrollPane scroll;
    private final Map<StackPane, ReliefRequest> pendingRoutes = new java.util.LinkedHashMap<>();
    private boolean previewCheckPending;
    private final Map<ReliefRequest, VBox> cards = new java.util.LinkedHashMap<>();
    private Label queueOrder;

    OpenRequestsPanel(ScrollPane scroll, Label message, Runnable onClaimed) {
        super(14);
        this.scroll = scroll;
        scroll.vvalueProperty().addListener((observable, before, after) -> schedulePreviewCheck());
        scroll.viewportBoundsProperty().addListener((observable, before, after) -> schedulePreviewCheck());
        layoutBoundsProperty().addListener((observable, before, after) -> schedulePreviewCheck());
        this.message = message;
        this.onClaimed = onClaimed;
        getStyleClass().add("volunteer-open-requests");
        getChildren().addAll(Pages.label("Open requests", "pg-h2"), activeNotice, list);
    }

    void refresh() {
        draw();
        Pages.fit(list);
        if (!distancesStarted && Pages.app().isVerifiedVolunteer()) {
            distancesStarted = true;
            loadDistances();
        }
    }

    /**
     * Builds the summary and cards.
     * Claim buttons are turned off while the volunteer has an active assignment.
     */
    private void draw() {
        list.getChildren().clear();
        pendingRoutes.clear();
        cards.clear();
        queueOrder = null;
        activeNotice.setVisible(false);
        activeNotice.setManaged(false);
        if (!Pages.app().isVerifiedVolunteer()) {
            list.getChildren().add(RequestCards.empty("Verification required",
                    "A verified volunteer can approve your account before you can view requests.", null));
            return;
        }
        boolean busy = Pages.app().hasActiveAssignment();
        activeNotice.setVisible(busy);
        activeNotice.setManaged(busy);
        List<ReliefRequest> open = new ArrayList<>(Pages.app().getOpenRequestsForVolunteers());
        VolunteerProfile me = Pages.user() == null ? null : Pages.user().getVolunteerProfile();
        boolean available = me != null && me.canClaimRequests();
        if (open.isEmpty()) {
            list.getChildren().add(RequestCards.empty("Nothing waiting right now",
                    "New resident requests will appear here.", null));
            return;
        }
        queueOrder = Pages.label(distancesLoaded ? "Highest priority first" : "Checking distances…", "rh-muted");
        var summary = RequestCards.summary(open.size() + (open.size() == 1 ? " open request" : " open requests"),
                queueOrder, busy ? Pages.pill("On assignment", "alert") :
                Pages.pill(available ? "Available to claim" : "Unavailable to claim", available ? "green" : "gold"));
        list.getChildren().add(summary);
        for (ReliefRequest request : open) {
            Button claim = new Button("Claim request");
            claim.getStyleClass().add("rh-btn-primary");
            claim.setDisable(busy || !available);
            claim.setOnAction(e -> {
                if (Pages.saveRequestAction(request, RequestAction.CLAIM, null)) {
                    RequestCards.say(message, request.requiresShelterCheckIn()
                            ? "Request claimed. Choose a shelter under Current assignment."
                            : "Request claimed. You can start work under Current assignment.");
                    onClaimed.run();
                    return;
                } else if (!Pages.app().hasActiveAssignment()) {
                    RequestCards.say(message, "This request could not be claimed.");
                }
                refresh();
            });
            cards.put(request, requestCard(request, claim));
        }
        orderCards();
    }

    private void orderCards() {
        if (cards.isEmpty()) return;
        var ordered = cards.keySet().stream().sorted(Comparator.comparing((ReliefRequest request) ->
                request.getPriority() == null ? 0 : request.getPriority().ordinal()).reversed()
                .thenComparing(request -> milesAway.getOrDefault(request.getRequestId(), Double.MAX_VALUE)))
                .map(cards::get).toList();
        var children = list.getChildren();
        children.setAll(java.util.stream.Stream.concat(java.util.stream.Stream.of(children.getFirst()), ordered.stream()).toList());
        schedulePreviewCheck();
    }

    private void schedulePreviewCheck() {
        if (previewCheckPending || pendingRoutes.isEmpty()) return;
        previewCheckPending = true;
        Platform.runLater(() -> {
            previewCheckPending = false;
            if (getScene() == null) return;
            var viewport = scroll.lookup(".viewport");
            if (viewport == null) return;
            var visible = viewport.localToScene(viewport.getLayoutBounds());
            var iterator = pendingRoutes.entrySet().iterator();
            while (iterator.hasNext()) {
                var entry = iterator.next();
                StackPane route = entry.getKey();
                if (route.getHeight() <= 0 || !visible.intersects(route.localToScene(route.getLayoutBounds()))) continue;
                try {
                    route.getChildren().setAll(App.createOpenRequestRoutePreview(entry.getValue()));
                } catch (IOException e) {
                    route.getChildren().setAll(Pages.label("Route preview unavailable", "rh-muted"));
                }
                iterator.remove();
            }
        });
    }

    private VBox requestCard(ReliefRequest request, Button claim) {
        FlowPane badges = new FlowPane(8, 4, RequestCards.priority(request));
        badges.setAlignment(Pos.CENTER_LEFT);
        FlowPane metadata = new FlowPane(18, 8, RequestCards.fact("Submitted by", Pages.requester(request)),
                RequestCards.fact("Submitted", Pages.when(request.getDateSubmitted())),
                RequestCards.fact("Callback phone", Pages.phone(request)));
        VBox detail = new VBox(9, RequestCards.fact("Help needed", Pages.story(request)), metadata);
        detail.getStyleClass().add("pg-review");
        Button review = new Button("Review request");
        review.getStyleClass().add("rh-btn-secondary");
        Runnable applyReview = () -> {
            boolean show = expanded.contains(request.getRequestId());
            detail.setVisible(show);
            detail.setManaged(show);
            review.setText(show ? "Hide details" : "Review request");
        };
        applyReview.run();
        review.setOnAction(e -> {
            if (!expanded.remove(request.getRequestId())) expanded.add(request.getRequestId());
            applyReview.run();
        });
        Label description = Pages.label(Pages.story(request), "rh-value");
        description.setMaxHeight(48);
        VBox need = new VBox(4, description, Pages.label(Pages.household(request), "rh-muted"));
        if (request.getMedicalNeeds() != null && !request.getMedicalNeeds().isBlank()) {
            need.getChildren().add(Pages.label("Medical needs: " + request.getMedicalNeeds(), "assignment-medical"));
        }
        badges.getChildren().addFirst(Pages.label(Pages.typeName(request.getType()), "pg-h3"));
        VBox copy = new VBox(6, badges, Pages.label(request.getLocation(), "rh-muted"), need,
                new FlowPane(8, 6, claim, review));
        StackPane route = new StackPane(Pages.label("Loading route preview…", "rh-muted"));
        route.setMinHeight(122);
        route.getStyleClass().add("open-request-route");
        pendingRoutes.put(route, request);
        VBox card = Pages.card(Pages.twoColumns(copy, route, 12), detail);
        card.getStyleClass().add("volunteer-request-card");
        card.setMinWidth(0);
        card.setSpacing(9);
        return card;
    }

    /** Loads straight-line distances without freezing the screen. */
    private void loadDistances() {
        Address start = App.getRouteStart();
        List<ReliefRequest> requests = List.copyOf(Pages.app().getOpenRequestsForVolunteers());
        Thread lookup = new Thread(() -> {
            Map<UUID, Double> distances = new HashMap<>();
            try {
                Coordinates from = MapTools.getInstance().getCoordinates(start);
                for (ReliefRequest request : requests) {
                    Address destination = Address.fromString(request.getLocation());
                    if (destination == null) continue;
                    try {
                        Coordinates to = MapTools.getInstance().getCoordinates(destination);
                        distances.put(request.getRequestId(), distanceInMiles(from, to));
                    } catch (IOException | IllegalStateException unavailable) {
                        // Keep checking the remaining requests.
                    }
                }
            } catch (IOException | IllegalStateException unavailable) {
                // Keep the urgency ordering when the starting address cannot be found.
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
            Platform.runLater(() -> {
                milesAway.putAll(distances);
                distancesLoaded = true;
                if (getScene() == null) return;
                if (queueOrder != null) queueOrder.setText("Highest priority first");
                orderCards();
            });
        });
        lookup.setDaemon(true);
        lookup.start();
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
