var map = null;
var markers = [];
var routeLine = null;
var routeCasing = null;
var routeMarkers = [];
var departureMarker = null;
var uscLocation = [33.9938, -81.0299];

function pinIcon(kind, symbol) {
    return L.divIcon({
        className: "",
        html: '<div class="pin pin-' + kind + '"><span>' + symbol + '</span></div>',
        iconSize: [30, 30],
        iconAnchor: [15, 34],
        popupAnchor: [0, -32]
    });
}

function createMap() {
    if (map !== null) {
        return;
    }

    map = L.map("map", { zoomControl: true }).setView(uscLocation, 15);

    L.tileLayer(
        "https://tile.openstreetmap.org/{z}/{x}/{y}.png",
        {
            maxZoom: 19,
            attribution: "&copy; OpenStreetMap contributors"
        }
    ).addTo(map);


}

window.showDeparture = function(position, label) {
    createMap();
    if (departureMarker) departureMarker.remove();
    departureMarker = null;
    if (!position) return;
    departureMarker = L.circleMarker(position, {
        radius: 7, color: "#f4faff", weight: 2.5,
        fillColor: "#218aff", fillOpacity: 1
    }).bindTooltip(label || "Starting point").addTo(map);
    if (routeLine === null) {
        var bounds = L.latLngBounds([position]);
        markers.forEach(function(marker) { bounds.extend(marker.getLatLng()); });
        if (markers.length) map.fitBounds(bounds, { padding: [36, 36], maxZoom: 15 });
        else map.setView(position, 14);
    }
};

window.showLocations = function(locations, selectInSidebar) {
    createMap();

    markers.forEach(function(marker) {
        marker.remove();
    });

    markers = [];

    var bounds = L.latLngBounds();
    if (departureMarker) bounds.extend(departureMarker.getLatLng());

    locations.forEach(function(location) {
        var position = [location.latitude, location.longitude];

        var popup = document.createElement("div");
        var address = document.createElement("div");
        address.className = "popup-title";
        address.textContent = location.address;
        popup.appendChild(address);

        if (!selectInSidebar) {
        var instructions = document.createElement("div");
        instructions.className = "popup-sub";
        instructions.textContent = "Choose how to get there:";
        popup.appendChild(instructions);

        ["Drive", "Walk", "Bike"].forEach(function(mode) {
            var button = document.createElement("button");
            button.textContent = mode;
            button.className = "route-option";
            button.onclick = function() {
                if (window.javaMap) {
                    window.javaMap.routeToAddress(location.address, mode);
                }
            };
            popup.appendChild(button);
        });

        }
        var marker = L.marker(position, { icon: pinIcon("shelter", "+") })
            .addTo(map);
        if (!selectInSidebar) marker.bindPopup(popup);

        marker.on("click", function() {
            if (window.javaMap) window.javaMap.inspectShelter(location.address);
        });
        markers.push(marker);
        bounds.extend(position);
    });

    if (locations.length === 1 && !departureMarker) {
        map.setView([locations[0].latitude, locations[0].longitude], 14);
    } else if (bounds.isValid()) {
        map.fitBounds(bounds, { padding: [40, 40], maxZoom: 15 });
    }
};

window.clearRoute = function() {
    if (routeLine !== null) routeLine.remove();
    if (routeCasing !== null) routeCasing.remove();
    routeMarkers.forEach(function(marker) { marker.remove(); });
    routeMarkers = [];
    routeLine = null;
    routeCasing = null;
};

window.showRoute = function(routePoints, preservePins) {
    createMap();

    window.clearRoute();

    // A route has its own start pin, so the USC pin is removed and the
    // first and last pins become "start" and "shelter".
    if (!preservePins) {
        markers.forEach(function(marker) { marker.remove(); });
        markers = [];
    }
    if (!preservePins && routePoints.length > 0) {
        var end = routePoints[routePoints.length - 1];
        routeMarkers.push(L.marker(end, { icon: pinIcon("shelter", "+") })
            .addTo(map).bindPopup('<div class="popup-title">Destination</div>'));
    }

    routeCasing = L.polyline(routePoints, { color: "white", weight: 9, opacity: 0.9 }).addTo(map);
    routeLine = L.polyline(routePoints, { color: "#73000a", weight: 5, opacity: 0.95 }).addTo(map);

    var bounds = routeLine.getBounds();
    if (preservePins) markers.forEach(function(marker) { bounds.extend(marker.getLatLng()); });
    map.fitBounds(bounds, { padding: [50, 50] });
};