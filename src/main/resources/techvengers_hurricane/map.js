var map = null;
var markers = [];
var routeLine = null;
var routeCasing = null;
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

function uscMarker() {
    return L.marker(uscLocation, { icon: pinIcon("usc", "U") })
        .bindPopup('<div class="popup-title">University of South Carolina</div>'
            + '<div class="popup-sub">Default starting point</div>');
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

    var usc = uscMarker().addTo(map);
    markers.push(usc);
}

window.showLocations = function(locations) {
    createMap();

    markers.forEach(function(marker) {
        marker.remove();
    });

    markers = [uscMarker().addTo(map)];

    var bounds = L.latLngBounds();
    bounds.extend(uscLocation);

    locations.forEach(function(location) {
        var position = [location.latitude, location.longitude];

        var popup = document.createElement("div");
        var address = document.createElement("div");
        address.className = "popup-title";
        address.textContent = location.address;
        popup.appendChild(address);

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

        var marker = L.marker(position, { icon: pinIcon("shelter", "+") })
            .addTo(map)
            .bindPopup(popup);

        markers.push(marker);
        bounds.extend(position);
    });

    if (locations.length === 1) {
        map.setView([locations[0].latitude, locations[0].longitude], 14);
    } else {
        map.fitBounds(bounds, { padding: [40, 40] });
    }
};

window.showRoute = function(routePoints) {
    createMap();

    if (routeLine !== null) routeLine.remove();
    if (routeCasing !== null) routeCasing.remove();

    // A route has its own start pin, so the USC pin is removed and the
    // first and last pins become "start" and "shelter".
    markers.forEach(function(marker) { marker.remove(); });
    markers = [];
    if (routePoints.length > 0) {
        var start = routePoints[0];
        var end = routePoints[routePoints.length - 1];
        markers.push(L.marker(start, { icon: pinIcon("start", "&#9679;") })
            .addTo(map).bindPopup('<div class="popup-title">Starting point</div>'));
        markers.push(L.marker(end, { icon: pinIcon("shelter", "+") })
            .addTo(map).bindPopup('<div class="popup-title">Destination</div>'));
    }

    routeCasing = L.polyline(routePoints, { color: "white", weight: 9, opacity: 0.9 }).addTo(map);
    routeLine = L.polyline(routePoints, { color: "#73000a", weight: 5, opacity: 0.95 }).addTo(map);

    map.fitBounds(routeLine.getBounds(), { padding: [50, 50] });
};