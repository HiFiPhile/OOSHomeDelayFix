package dev.hifiphile.ooshomedelayfix;

/** A saved ACTIVE report is never treated as a response to a fresh request. */
final class StatusState {
    static String title(String request, String response, String version, String state, boolean waiting) {
        if (request.isEmpty() || !request.equals(response)) return waiting ? "Checking connection…" : "Launcher not connected";
        if (!RuntimeBridge.VERSION.equals(version)) return "Restart required";
        if ("ACTIVE".equals(state)) return "Active";
        if ("INACTIVE".equals(state)) return "Inactive";
        if ("WARNING".equals(state)) return "Hook warning";
        return "Checking compatibility…";
    }
}
