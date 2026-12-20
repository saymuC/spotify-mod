package com.saymuc.spotifymod.client;

/** Shared drawing and hit-test geometry: the same transforms are used for any GUI scale. */
final class PanelLayout {
    static final int MARGIN = 4;
    enum Action { NONE, DRAG, PREVIOUS, TOGGLE, NEXT, VOLUME_DOWN, VOLUME_UP, LYRICS, SEEK }
    record Rect(int x, int y, int w, int h) {
        boolean contains(double px, double py) { return px >= x && px < x + w && py >= y && py < y + h; }
    }
    record Template(int width, int height, Rect cover, int textX, int titleY, int artistY,
                    int controlsX, int controlsY, int controlWidth, int lyricY, Rect progress) {
        Rect control(int index) { return new Rect(controlsX + index * controlWidth, controlsY, controlWidth, 16); }
        Action action(double x, double y) {
            if (!new Rect(0, 0, width, height).contains(x, y)) return Action.NONE;
            if (y < 13) return Action.DRAG;
            for (int i = 0; i < CONTROL_ACTIONS.length; i++) if (control(i).contains(x, y)) return CONTROL_ACTIONS[i];
            if (progress.contains(x, y)) return Action.SEEK;
            return Action.NONE;
        }
    }
    private static final Action[] CONTROL_ACTIONS = {Action.PREVIOUS, Action.TOGGLE, Action.NEXT,
            Action.VOLUME_DOWN, Action.VOLUME_UP, Action.LYRICS};
    private static final Template COMPACT = new Template(174, 76, new Rect(8, 15, 32, 32),
            46, 15, 27, 46, 39, 20, 57, new Rect(8, 68, 158, 5));
    private static final Template WIDE = new Template(232, 82, new Rect(8, 15, 48, 48),
            64, 16, 28, 64, 42, 26, 63, new Rect(8, 74, 216, 5));
    private static final Template CARD = new Template(148, 174, new Rect(28, 15, 92, 92),
            8, 111, 123, 8, 136, 22, 154, new Rect(8, 166, 132, 5));

    static Template template(PlayerPreferences.Format format) {
        return switch (format) { case COMPACT -> COMPACT; case WIDE -> WIDE; case CARD -> CARD; };
    }

    record Placement(Template template, double x, double y, double scale, double travelX, double travelY,
                     double marginX, double marginY) {
        boolean contains(double px, double py) {
            return px >= x && px < x + template.width * scale && py >= y && py < y + template.height * scale;
        }
        double localX(double px) { return (px - x) / scale; }
        double localY(double py) { return (py - y) / scale; }
        Action action(double px, double py) { return template.action(localX(px), localY(py)); }
        PlayerPreferences.Position positionAt(double left, double top, PlayerPreferences.Position fallback) {
            return new PlayerPreferences.Position(travelX > 0 ? (left - marginX) / travelX : fallback.x(),
                    travelY > 0 ? (top - marginY) / travelY : fallback.y());
        }
        double seekFraction(double px) {
            return Math.max(0, Math.min(1, (localX(px) - template.progress.x) / template.progress.w));
        }
    }

    static Placement place(PlayerPreferences.Format format, PlayerPreferences.Size size,
                           PlayerPreferences.Position position, int width, int height) {
        Template template = template(format);
        double marginX = Math.min(MARGIN, Math.max(0, (width - 1) / 2.0));
        double marginY = Math.min(MARGIN, Math.max(0, (height - 1) / 2.0));
        double availableX = Math.max(1, width - 2 * marginX);
        double availableY = Math.max(1, height - 2 * marginY);
        double scale = Math.min(size.scale, Math.min(availableX / template.width, availableY / template.height));
        double travelX = Math.max(0, availableX - template.width * scale);
        double travelY = Math.max(0, availableY - template.height * scale);
        return new Placement(template, marginX + position.x() * travelX, marginY + position.y() * travelY,
                scale, travelX, travelY, marginX, marginY);
    }
}
