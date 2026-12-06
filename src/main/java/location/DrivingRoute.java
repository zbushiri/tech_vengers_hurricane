package location;

import java.util.ArrayList;
import java.util.List;

/**
 * Departure and destination locations with coordinates used to draw a driving route.
 * @author Team Tech-vengers
 */
public class DrivingRoute {

    private final MapLocation startingLocation;
    private final MapLocation endingLocation;
    private final ArrayList<Coordinates> routePoints;
    private final List<String> instructions;
    private final double durationSeconds;
    private final double distanceMeters;

    /**
     * Creates a drawable route with departure, destination and route coordinates.
     * @param startingLocation departure address and its coordinates
     * @param endingLocation destination address and its coordinates
     * @param routePoints ordered coordinates forming the driving route
     */
    public DrivingRoute(
            MapLocation startingLocation,
            MapLocation endingLocation,
            ArrayList<Coordinates> routePoints
    ) {
        this(startingLocation, endingLocation, routePoints, List.of());
    }

    public DrivingRoute(MapLocation startingLocation, MapLocation endingLocation,
            ArrayList<Coordinates> routePoints, List<String> instructions) {
        this(startingLocation, endingLocation, routePoints, instructions, Double.NaN);
    }

    public DrivingRoute(MapLocation startingLocation, MapLocation endingLocation,
            ArrayList<Coordinates> routePoints, List<String> instructions, double durationSeconds) {
        this(startingLocation, endingLocation, routePoints, instructions, durationSeconds, Double.NaN);
    }

    public DrivingRoute(MapLocation startingLocation, MapLocation endingLocation,
            ArrayList<Coordinates> routePoints, List<String> instructions, double durationSeconds, double distanceMeters) {
        this.instructions = List.copyOf(instructions);
        this.distanceMeters = distanceMeters;
        this.durationSeconds = durationSeconds;
        this.startingLocation = startingLocation;
        this.endingLocation = endingLocation;
        this.routePoints = new ArrayList<>(routePoints);
    }

    /**
     * Returns the starting location.
     * @return the starting location
     */
    public MapLocation getStartingLocation() {
        return startingLocation;
    }

    /**
     * Returns the ending location.
     * @return the ending location
     */
    public MapLocation getEndingLocation() {
        return endingLocation;
    }

    /**
     * Returns the route points.
     * @return the route points
     */
    public ArrayList<Coordinates> getRoutePoints() {
        return new ArrayList<>(routePoints);
    }
    public List<String> getInstructions() { return instructions; }

    /** Returns the routing estimate in seconds, or NaN if the service omitted it. */
    public double getDurationSeconds() { return durationSeconds; }

    /** Returns the route distance in meters, or NaN when the service omitted it. */
    public double getDistanceMeters() { return distanceMeters; }
}
