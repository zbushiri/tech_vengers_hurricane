const share = document.getElementById("share");
const statusMessage = document.getElementById("status");

async function sendLocation(result, message) {
    try {
        const response = await fetch(window.location.pathname, { method: "POST", body: result });
        if (!response.ok) throw new Error("Location request ended");
        statusMessage.textContent = message + " Returning to Gamecock Relief. If the app stays behind this window, switch back to it.";
    } catch {
        statusMessage.textContent = "The request has ended. Return to Gamecock Relief and select Locate me again.";
    }
}

share.addEventListener("click", () => {
    share.disabled = true;
    statusMessage.textContent = "Waiting for your browser to find your location…";
    if (!navigator.geolocation) {
        sendLocation("unavailable", "Location is unavailable in this browser.");
        return;
    }
    navigator.geolocation.getCurrentPosition(({ coords }) => {
        sendLocation(`${coords.latitude},${coords.longitude}`, "Location sent.");
    }, (error) => {
        if (error.code === 1) sendLocation("denied", "Location access was declined.");
        else if (error.code === 3) sendLocation("timeout", "The location request timed out.");
        else sendLocation("unavailable", "Your browser could not find your location.");
    }, { timeout: 15000, maximumAge: 0 });
});
