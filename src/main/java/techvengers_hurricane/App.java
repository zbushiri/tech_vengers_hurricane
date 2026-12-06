package techvengers_hurricane;

import java.io.IOException;

import controllers.MapController;
import controllers.MapController.PreviewLayout;
import controllers.ShelterMapPageController;
import location.Address;
import model.Shelter;
import model.ReliefRequest;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import model.HurricaneReliefApp;
import model.User;

/**
 * Launches the original two-screen JavaFX template application.
 * @author Team Tech-vengers
 */
public class App extends Application {

    /**
     * Creates the JavaFX template application.
     */
    public App() { }


    private static Scene scene;
    private static HurricaneReliefApp reliefApp;

    /**
     * Returns the shared application facade, loading the JSON data the first time it is needed.
     * @return the facade used by every screen
     */
    public static HurricaneReliefApp getReliefApp() {
        if (reliefApp == null) {
            reliefApp = new HurricaneReliefApp();
            reliefApp.initialize();
        }
        return reliefApp;
    }

    /**
     * Loads the sign-in screen and displays the application window.
     * @param stage JavaFX window to display
     * @throws IOException if the home FXML resource cannot be loaded
     */
    @Override
    @SuppressWarnings("exports")
    public void start(Stage stage) throws IOException {
        scene = new Scene(loadFXML("login"), 1200, 760);
        stage.setTitle("Gamecock Relief Network");
        stage.setMinWidth(960);
        stage.setMinHeight(640);
        stage.setScene(scene);
        stage.show();
        javafx.application.Platform.runLater(MapController::prepareMapViewer);
    }

    /**
     * Switches to the map screen and pins every shelter.
     * @throws IOException if map_view.fxml cannot be loaded
     */
    public static void showShelterMap() throws IOException {
        showShelterMap(null);
    }

    /**
     * Opens the shelter map with a return destination.
     * @param backScene page to return to
     * @throws IOException if the map screen cannot load
     */
    public static void showShelterMap(String backScene) throws IOException {
        openShelterMap(backScene, getRouteStart());
    }

    /**
     * Opens the shelter map with one shelter selected.
     * @param shelter the destination shelter
     * @throws IOException if the map screen cannot load
     */
    public static void showRouteMap(Shelter shelter) throws IOException {
        showRouteMap(shelter, getRouteStart());
    }

    public static void showRouteMap(Shelter shelter, Address origin) throws IOException {
        openShelterMap("shelterdetails", origin).selectShelter(shelter);
    }

    private static MapController openShelterMap(String backScene, Address origin) throws IOException {
        boolean signedIn = getReliefApp().getCurrentUser() != null;
        FXMLLoader loader = new FXMLLoader(App.class.getResource(signedIn ? "sheltermap.fxml" : "map_view.fxml"));
        Parent root = loader.load();
        MapController controller = signedIn
                ? ((ShelterMapPageController) loader.getController()).map()
                : loader.getController();
        controller.setBackScene(backScene);
        controller.setRouteStart(origin);
        scene.setRoot(root);
        controller.showShelters(getReliefApp().getShelters());
        return controller;
    }

    public static Parent createShelterRoutePreview(Shelter shelter, Address origin) throws IOException {
        return createRoutePreview(origin, Address.fromString(shelter.getAddress()), PreviewLayout.SUMMARY);
    }

    public static Parent createRequestRoutePreview(ReliefRequest request) throws IOException {
        return createRoutePreview(getRouteStart(), Address.fromString(request.getLocation()), PreviewLayout.SUMMARY);
    }

    public static Parent createAssignmentRoutePreview(ReliefRequest request) throws IOException {
        return createRoutePreview(getRouteStart(), Address.fromString(request.getLocation()), PreviewLayout.ESTIMATES_BELOW);
    }

    public static Parent createOpenRequestRoutePreview(ReliefRequest request) throws IOException {
        return createRoutePreview(getRouteStart(), Address.fromString(request.getLocation()), PreviewLayout.ESTIMATES_RIGHT);
    }

    private static Parent createRoutePreview(Address origin, Address destination, PreviewLayout layout) throws IOException {
        FXMLLoader loader = new FXMLLoader(App.class.getResource("map_view.fxml"));
        Parent root = loader.load();
        MapController controller = loader.getController();
        controller.showRoutePreview(origin, destination, layout);
        return root;
    }

    /**
     * Builds a small route map to one shelter that can sit inside another page.
     * @param shelter the destination shelter
     * @return the map with its travel options, without a Back button
     * @throws IOException if map_view.fxml cannot be loaded
     */
    public static Parent createShelterRouteMap(Shelter shelter) throws IOException {
        FXMLLoader loader = new FXMLLoader(App.class.getResource("map_view.fxml"));
        Parent root = loader.load();
        MapController controller = loader.getController();
        controller.hideBackButton();
        controller.showRouteOnMap(getRouteStart(), Address.fromString(shelter.getAddress()));
        return root;
    }

    /**
     * Opens a route from the volunteer's location to a resident request.
     * @param request request the volunteer is reviewing
     * @throws IOException if the map screen cannot be loaded
     */
    public static void showRequestMap(ReliefRequest request) throws IOException {
        FXMLLoader loader = new FXMLLoader(App.class.getResource("map_view.fxml"));
        Parent root = loader.load();
        MapController controller = loader.getController();
        controller.setBackAction(controllers.Pages::goToVolunteerRequests);
        scene.setRoot(root);

        controller.showRouteOnMap(getRouteStart(), Address.fromString(request.getLocation()));
    }

    public static Address getRouteStart() {
        User user = getReliefApp().getCurrentUser();
        Address start = user == null ? null : Address.fromString(user.getDepartureAddress());
        return start != null && start.hasPostalFormat()
                ? start : Address.fromString(HurricaneReliefApp.DEFAULT_DEPARTURE_ADDRESS);
    }

    /**
     * Replaces the current scene contents with another FXML screen.
     * @param fxml resource name without the .fxml extension
     * @throws IOException if the requested FXML resource cannot be loaded
     */
    public static void setRoot(String fxml) throws IOException {
        scene.setRoot(loadFXML(fxml));
    }
    /**
     * Loads an FXML resource.
     * @param fxml the name of the FXML resource to load
     * @return the loaded parent node
     * @throws IOException if the FXML resource cannot be loaded
     */
    private static Parent loadFXML(String fxml) throws IOException {
        FXMLLoader fxmlLoader = new FXMLLoader(App.class.getResource(fxml + ".fxml"));
        return fxmlLoader.load();
    }

    /**
     * Launches the original JavaFX template application.
     * @param args command-line arguments; unused by this entry point
     */
    public static void main(String[] args) {
        launch();
    }

}