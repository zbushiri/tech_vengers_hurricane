package controllers;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.HashMap;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.Executors;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import location.Address;
import location.MapTools;
import model.HurricaneReliefApp.RequestAction;
import model.HurricaneReliefApp;
import model.ReliefRequest;
import model.RequestStatus;
import model.RequestType;
import model.Shelter;
import model.ShelterList;
import model.User;
import model.VolunteerProfile;
import techvengers_hurricane.App;

/**
 * Shared navigation state and small UI helpers used by every page after login.
 * @author nate sheffield
 */
public final class Pages {
    /** FXML name of the page that is showing, used to highlight the sidebar. */
    static String current = "rolehome";
    /** Request picked on the previous page (details, edit, confirmation). */
    static ReliefRequest selectedRequest;
    /** Shelter picked on the Find shelters page. */
    static Shelter selectedShelter;
    /** True when the request form should edit {@link #selectedRequest} instead of creating one. */
    static boolean editing;

    private static Map<UUID, Double> miles = Map.of();
    private static final List<Runnable> distanceCallbacks = new ArrayList<>();
    private static boolean loadingMiles;
    private static int distanceGeneration;
    private static String distanceOrigin;
    private static Thread distanceWorker;

    static void resetDistances() {
        distanceGeneration++;
        if (distanceWorker != null) distanceWorker.interrupt();
        distanceWorker = null;
        distanceOrigin = null;
        miles = Map.of();
        loadingMiles = false;
        distanceCallbacks.clear();
    }

    private Pages() { }

    static void showStormAlert(javafx.scene.Node panel, Label name) {
        model.HurricaneEvent storm = model.DataLoader.getHurricanes().stream()
                .filter(event -> event.getStatus() == model.EventStatus.ACTIVE).findFirst().orElse(null);
        panel.setVisible(storm != null);
        panel.setManaged(storm != null);
        if (storm != null) name.setText(storm.getName());
    }

    /**
     * Switches the window to another page.
     * @param page FXML name without the .fxml extension
     */
    static void go(String page) {
        String previous = current;
        current = page;
        try {
            if ("shelters".equals(page)) {
                App.showShelterMap("shelters".equals(previous) || "shelterdetails".equals(previous)
                        ? "rolehome" : previous);
            } else {
                App.setRoot(page);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static boolean openVolunteerRequests;

    public static void goToVolunteerRequests() {
        openVolunteerRequests = true;
        try {
            go("myassignments");
        } finally {
            openVolunteerRequests = false;
        }
    }

    static void goToShelter(Shelter shelter, Address origin) {
        String previous = current;
        current = "shelters";
        try {
            App.showRouteMap(shelter, origin);
        } catch (IOException e) {
            current = previous;
            throw new UncheckedIOException(e);
        }
    }

    static void configureRequestHelp(javafx.scene.control.Button button) {
        boolean resident = user() != null && !isVolunteer();
        button.setVisible(resident);
        button.setManaged(resident);
        button.setOnAction(event -> startRequest(button));
    }

    static void showProfileDialog(Node anchor, javafx.scene.Parent content, String title,
            double maxWidth, double maxHeight) {
        var owner = anchor.getScene().getWindow();
        var scene = new javafx.scene.Scene(content, javafx.scene.paint.Color.TRANSPARENT);
        var dialog = new javafx.stage.Stage(javafx.stage.StageStyle.TRANSPARENT);
        dialog.initOwner(owner);
        dialog.initModality(javafx.stage.Modality.WINDOW_MODAL);
        dialog.setTitle(title);
        dialog.setScene(scene);
        double width = Math.min(maxWidth, owner.getWidth() - 24);
        double height = Math.min(maxHeight, owner.getHeight() - 24);
        dialog.setWidth(width);
        dialog.setHeight(height);
        dialog.setX(owner.getX() + (owner.getWidth() - width) / 2);
        dialog.setY(owner.getY() + (owner.getHeight() - height) / 2);
        scene.addEventHandler(javafx.scene.input.KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == javafx.scene.input.KeyCode.ESCAPE) {
                event.consume();
                dialog.close();
            }
        });
        dialog.showAndWait();
        anchor.requestFocus();
    }

    static void logout() throws IOException {
        app().logout();
        resetDistances();
        current = "rolehome";
        selectedRequest = null;
        selectedShelter = null;
        editing = false;
        App.setRoot("login");
    }

    static void startRequest(Node anchor) {
        if (user() != null && !isVolunteer()) RequestFormController.showNewRequest(anchor);
    }

    /**
     * Returns the shared application facade.
     * @return the facade
     */
    static HurricaneReliefApp app() { return App.getReliefApp(); }

    /**
     * Returns the logged-in user.
     * @return the user, or null
     */
    static User user() { return app().getCurrentUser(); }

    /**
     * Checks whether the logged-in user is a volunteer.
     * @return true for volunteers
     */
    static boolean isVolunteer() { return user() != null && user().getVolunteerProfile() != null; }

    static boolean saveRequestAction(ReliefRequest request, RequestAction action, Shelter shelter) {
        try {
            return app().saveRequestAction(request.getRequestId(), action, shelter);
        } catch (IOException failure) {
            new Alert(Alert.AlertType.ERROR, failure.getMessage()).showAndWait();
            return false;
        }
    }

    /**
     * Saves the current changes and offers a retry without repeating the action.
     * @return true if the changes were saved
     */
    static boolean save() {
        ButtonType retry = new ButtonType("Retry save");
        while (!app().saveData()) {
            if (app().hasSaveConflict()) {
                new Alert(Alert.AlertType.ERROR,
                        "Another session saved newer data. Your changes were not saved. Reopen the app before making further changes.")
                        .showAndWait();
                return false;
            }
            Alert alert = new Alert(Alert.AlertType.ERROR,
                    "The app could not save your changes. They are still in this session.",
                    retry, ButtonType.CLOSE);
            alert.setHeaderText("Changes could not be saved");
            if (alert.showAndWait().orElse(ButtonType.CLOSE) != retry) return false;
        }
        return true;
    }

    /**
     * Makes a label with style classes.
     * @param text label text
     * @param styles CSS classes
     * @return the label
     */
    static Label label(String text, String... styles) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.getStyleClass().addAll(styles);
        return label;
    }

    /**
     * Makes a status pill.
     * @param text pill text
     * @param tone one of red, gold, green, alert, blue, grey
     * @return the pill
     */
    static Label pill(String text, String tone) {
        Label pill = new Label(text);
        pill.getStyleClass().addAll("rh-pill", "pg-pill-" + tone);
        pill.setMinWidth(Label.USE_PREF_SIZE);
        return pill;
    }

    /** Measures wrapped content after assigning each column its share of the available width. */
    static GridPane twoColumns(Region left, Region right, double gap) {
        GridPane grid = new GridPane();
        grid.setHgap(gap);
        for (Region child : List.of(left, right)) {
            ColumnConstraints column = new ColumnConstraints();
            column.setPercentWidth(50);
            grid.getColumnConstraints().add(column);
            child.setMinWidth(0);
            child.setMaxWidth(Double.MAX_VALUE);
            GridPane.setValignment(child, javafx.geometry.VPos.TOP);
            GridPane.setFillHeight(child, false);
        }
        grid.addRow(0, left, right);
        return grid;
    }

    /**
     * Stops buttons and pills from shrinking and cutting off their text.
     * @param root the part of the page to fix
     */
    static void fit(Node root) {
        for (Node node : root.lookupAll(".button")) {
            ((javafx.scene.control.Control) node).setMinWidth(javafx.scene.control.Control.USE_PREF_SIZE);
        }
        for (Node node : root.lookupAll(".toggle-button")) {
            ((javafx.scene.control.Control) node).setMinWidth(javafx.scene.control.Control.USE_PREF_SIZE);
        }
    }

    /**
     * Puts the faint gamecock logo behind a page's scrolling content, bottom right, so the white space has some flavor.
     * Cards stay on top of it and it never blocks a click.
     * @param root the page's root pane
     */
    static void addWatermark(javafx.scene.Node root) {
        javafx.scene.Node found = root == null ? null : root.lookup(".pg-scroll");
        java.net.URL url = Pages.class.getResource("/techvengers_hurricane/images/gamecock-watermark.png");
        if (!(found instanceof javafx.scene.control.ScrollPane scroll) || url == null
                || !(scroll.getParent() instanceof VBox parent)) return;
        javafx.scene.image.ImageView logo = new javafx.scene.image.ImageView(new javafx.scene.image.Image(url.toExternalForm()));
        logo.setPreserveRatio(true);
        logo.setFitWidth(320);
        logo.setOpacity(0.10);
        logo.setMouseTransparent(true);
        javafx.scene.layout.StackPane.setAlignment(logo, javafx.geometry.Pos.BOTTOM_RIGHT);
        javafx.scene.layout.StackPane.setMargin(logo, new javafx.geometry.Insets(0, 24, 12, 0));
        javafx.scene.layout.StackPane stage = new javafx.scene.layout.StackPane();
        stage.getStyleClass().add("pg-stage");
        VBox.setVgrow(stage, javafx.scene.layout.Priority.ALWAYS);
        int index = parent.getChildren().indexOf(scroll);
        parent.getChildren().remove(scroll);
        stage.getChildren().addAll(logo, scroll);
        parent.getChildren().add(index, stage);
    }

    /**
     * Makes a white card.
     * @param children card contents
     * @return the card
     */
    static VBox card(Node... children) {
        VBox card = new VBox(8, children);
        card.getStyleClass().add("rh-card");
        return card;
    }

    /**
     * Short request code like GR-1A2B3C.
     * @param request the request
     * @return the code
     */
    static String code(ReliefRequest request) {
        return "GR-" + request.getRequestId().toString().substring(0, 6).toUpperCase();
    }

    /**
     * Friendly request type name used by the Figma.
     * @param type request type
     * @return display name
     */
    static String typeName(RequestType type) {
        if (type == null) return "Request";
        return switch (type) {
            case TRANSPORTATION -> "Transportation";
            case FOOD -> "Food and water";
            case SUPPLIES -> "Emergency supplies";
            case MEDICAL -> "Medical assistance";
            case SHELTER -> "Shelter";
            case HAZARD -> "Hazard";
            default -> "Other";
        };
    }

    /**
     * Request types offered on the request form, in Figma order.
     * @return the types
     */
    static List<RequestType> formTypes() {
        return List.of(RequestType.TRANSPORTATION, RequestType.FOOD, RequestType.SUPPLIES, RequestType.MEDICAL);
    }

    /**
     * Friendly status name.
     * @param status request status
     * @return display name
     */
    static String statusName(RequestStatus status) {
        if (status == null) return "Submitted";
        return switch (status) {
            case ASSIGNED -> "Assigned";
            case IN_PROGRESS -> "In progress";
            case FULFILLED, COMPLETE -> "Complete";
            case CANCELLED -> "Cancelled";
            default -> "Submitted";
        };
    }

    /**
     * Pill tone for a status.
     * @param status request status
     * @return tone name
     */
    static String statusTone(RequestStatus status) {
        if (status == null) return "gold";
        return switch (status) {
            case ASSIGNED, IN_PROGRESS -> "blue";
            case FULFILLED, COMPLETE -> "green";
            case CANCELLED -> "grey";
            default -> "gold";
        };
    }

    /**
     * First name of the assigned volunteer.
     * @param request the request
     * @return the name, or "Pending"
     */
    static String helper(ReliefRequest request) {
        VolunteerProfile volunteer = request.getAssignedVolunteer();
        return volunteer == null ? "Pending" : volunteer.getFirstName();
    }

    /**
     * Full name of the person who submitted a request.
     * @param request the request
     * @return the name, or "Resident"
     */
    static String requester(ReliefRequest request) {
        User owner = request.getSubmittedBy();
        return owner == null ? "Resident" : owner.getFirstName() + " " + owner.getLastName();
    }

    /**
     * Formats a date like "Nov 11, 3:42 PM".
     * @param date the date
     * @return the text, or "Recently"
     */
    static String when(Date date) {
        return date == null ? "Recently" : new SimpleDateFormat("MMM d, h:mm a").format(date);
    }

    /**
     * Household text like "4 people · 1 dog".
     * @param request the request
     * @return the text
     */
    static String household(ReliefRequest request) {
        int people = request.getNumberOfPeopleNeeded();
        String text = people + (people == 1 ? " person" : " people");
        String notes = request.getAnimalNotes();
        if (notes != null && !notes.isBlank()) return text + " · " + notes;
        int pets = request.getNumberOfAnimals();
        return pets == 0 ? text + " · No pets" : text + " · " + pets + (pets == 1 ? " pet" : " pets");
    }

    /**
     * Medical needs or "None reported".
     * @param request the request
     * @return the text
     */
    static String medical(ReliefRequest request) {
        String needs = request.getMedicalNeeds();
        return needs == null || needs.isBlank() ? "None reported" : needs;
    }

    /**
     * Callback number for the request, with support for older records.
     * @param request the request
     * @return the phone, or "Not provided"
     */
    static String phone(ReliefRequest request) {
        String phone = request.getCallbackPhone();
        return phone == null || phone.isBlank() ? "Not provided" : phone;
    }

    /**
     * The "What happened?" text without the saved phone line.
     * @param request the request
     * @return the text
     */
    static String story(ReliefRequest request) { return request.getAssignmentNotes(); }

    /**
     * All shelters loaded from the JSON data.
     * @return the shelters
     */
    static List<Shelter> shelters() { return ShelterList.getInstance().getShelters(); }

    /**
     * Finds a shelter by id.
     * @param id shelter id
     * @return the shelter, or null
     */
    static Shelter shelter(UUID id) {
        if (id == null) return null;
        for (Shelter shelter : shelters()) {
            if (id.equals(shelter.getShelterId())) return shelter;
        }
        return null;
    }

    /**
     * Checks whether a shelter is open.
     * @param shelter the shelter
     * @return true when open
     */
    static boolean isOpen(Shelter shelter) { return shelter.hasSpace(); }

    static Label shelterStatusPill(Shelter shelter) {
        return switch (shelter.getStatus()) {
            case OPEN -> pill("Open", "green");
            case FULL -> pill("Full", "gold");
            case CLOSED -> pill("Closed", "alert");
        };
    }

    static String accommodationName(model.Accommodation accommodation) {
        return switch (accommodation) {
            case PET_FRIENDLY -> "Pets allowed";
            case MEDICAL_SUPPORT -> "Medical support";
            case WHEELCHAIR_ACCESSIBLE -> "Wheelchair accessible";
        };
    }

    /**
     * Driving miles from the user's address, once loaded.
     * @param shelter the shelter
     * @return miles, or null when not known yet
     */
    static boolean isLoadingDistances() { return loadingMiles; }

    static Double miles(Shelter shelter) { return miles.get(shelter.getShelterId()); }

    /**
     * Distance text like "2.4 mi".
     * @param shelter the shelter
     * @return the text
     */
    static String addressWithDistance(Shelter shelter) {
        Double distance = miles(shelter);
        return distance == null ? shelter.getAddress()
                : shelter.getAddress() + String.format(" · %.1f miles away", distance);
    }

    static String distance(Shelter shelter) {
        Double miles = miles(shelter);
        return miles == null ? "Distance unavailable" : String.format("%.1f mi", miles);
    }

    /**
     * Looks up driving distances to every shelter in the background, using the map API.
     * @param done runs on the UI thread when finished
     */
    static void loadDistances(Runnable done) {
        User current = user();
        if (current != null) loadDistances(Address.fromString(current.getDepartureAddress()), done);
    }

    static void loadDistances(Address start, Runnable done) {
        if (start != null) loadDistances(start.toString(), end -> MapTools.getInstance().route(start, end), done);
    }

    static void loadDeviceDistances(location.Coordinates start, Runnable done) {
        String origin = start.getLatitude() + "," + start.getLongitude();
        loadDistances(origin, end -> MapTools.getInstance().routeFromDevice(start, end), done);
    }

    @FunctionalInterface
    private interface DistanceRoute {
        location.RoutePlan to(Address end) throws IOException;
    }

    private static void loadDistances(String origin, DistanceRoute route, Runnable done) {
        if (!origin.equals(distanceOrigin)) {
            resetDistances();
            distanceOrigin = origin;
        }
        if (loadingMiles) {
            distanceCallbacks.add(done);
            return;
        }
        Map<UUID, Double> cached = miles;
        List<Shelter> destinations = shelters().stream()
                .filter(shelter -> !cached.containsKey(shelter.getShelterId()))
                .toList();
        if (destinations.isEmpty()) return;
        distanceCallbacks.add(done);
        loadingMiles = true;
        int generation = distanceGeneration;
        distanceWorker = Thread.ofVirtual().start(() -> {
            Map<UUID, Double> results = new HashMap<>(cached);
            var workers = Executors.newFixedThreadPool(Math.min(3, destinations.size()),
                    Thread.ofVirtual().factory());
            try {
                var completed = new ExecutorCompletionService<ShelterDistance>(workers);
                for (Shelter shelter : destinations) {
                    completed.submit(() -> calculateDistance(shelter, route));
                }
                for (int index = 0; index < destinations.size(); index++) {
                    ShelterDistance distance = completed.take().get();
                    if (distance == null) continue;
                    results.put(distance.shelterId(), distance.miles());
                    Map<UUID, Double> snapshot = Map.copyOf(results);
                    Platform.runLater(() -> {
                        if (generation != distanceGeneration) return;
                        miles = snapshot;
                        List.copyOf(distanceCallbacks).forEach(Runnable::run);
                    });
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } catch (java.util.concurrent.ExecutionException failure) {
                // Keep the distances that completed before the lookup failed.
            } finally {
                workers.shutdownNow();
            }
            Platform.runLater(() -> {
                if (generation != distanceGeneration) return;
                miles = Map.copyOf(results);
                loadingMiles = false;
                distanceWorker = null;
                List<Runnable> callbacks = List.copyOf(distanceCallbacks);
                distanceCallbacks.clear();
                callbacks.forEach(Runnable::run);
            });
        });
    }

    private record ShelterDistance(UUID shelterId, double miles) { }

    private static ShelterDistance calculateDistance(Shelter shelter, DistanceRoute route) {
        Address destination = Address.fromString(shelter.getAddress());
        if (destination == null) return null;
        try {
            double meters = route.to(destination).distanceMeters();
            return new ShelterDistance(shelter.getShelterId(), meters / ShelterList.METERS_PER_MILE);
        } catch (IOException | RuntimeException unavailable) {
            return null;
        }
    }

    /**
     * Copies a Google Maps directions link for the shelter to the clipboard.
     * @param shelter the destination
     */
    static void copyDirections(Shelter shelter) {
        ClipboardContent content = new ClipboardContent();
        content.putString("https://www.google.com/maps/dir/?api=1&destination="
                + URLEncoder.encode(shelter.getAddress(), StandardCharsets.UTF_8));
        Clipboard.getSystemClipboard().setContent(content);
    }
}
