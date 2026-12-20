package com.saymuc.spotifymod.client;

/** Own only pointer presses that started inside the overlay, even when released outside. */
final class PanelPointer {
    private int captured;
    private boolean dragging;
    private double offsetX, offsetY;
    private PlayerPreferences.Position position;

    boolean captured(int button) { return button >= 0 && button < 31 && (captured & (1 << button)) != 0; }

    boolean press(PanelLayout.Placement placement, double x, double y, int button, PlayerPreferences.Position start) {
        if (button < 0 || button >= 31 || !placement.contains(x, y)) return false;
        captured |= 1 << button;
        if (button == 0 && placement.action(x, y) == PanelLayout.Action.DRAG) {
            dragging = true;
            offsetX = x - placement.x();
            offsetY = y - placement.y();
            position = start;
        }
        return true;
    }

    boolean drag(PanelLayout.Placement placement, double x, double y, int button) {
        if (!captured(button)) return false;
        if (button == 0 && dragging)
            position = placement.positionAt(x - offsetX, y - offsetY, position);
        return true;
    }

    PlayerPreferences.Position preview(PlayerPreferences.Position saved) { return dragging ? position : saved; }

    record Release(boolean consumed, PlayerPreferences.Position position) {}
    Release release(int button) {
        if (!captured(button)) return new Release(false, null);
        captured &= ~(1 << button);
        if (button == 0 && dragging) {
            dragging = false;
            PlayerPreferences.Position result = position;
            position = null;
            return new Release(true, result);
        }
        return new Release(true, null);
    }
}
