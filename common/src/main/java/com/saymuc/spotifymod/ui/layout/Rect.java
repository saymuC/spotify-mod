package com.saymuc.spotifymod.ui.layout;

/** Immutable logical-pixel rectangle; right and bottom are exclusive. */
public final class Rect {
    public static final Rect EMPTY = new Rect(0, 0, 0, 0);
    public final int x, y, width, height;

    public Rect(int x, int y, int width, int height) {
        if (width < 0 || height < 0) throw new IllegalArgumentException("negative extent");
        this.x = x; this.y = y; this.width = width; this.height = height;
    }

    public int right() { return x + width; }
    public int bottom() { return y + height; }
    public boolean empty() { return width == 0 || height == 0; }
    public boolean contains(double px, double py) {
        return px >= x && px < right() && py >= y && py < bottom();
    }
    public Rect inset(int amount) {
        if (amount < 0) throw new IllegalArgumentException("negative inset");
        int dx = Math.min(amount, width / 2), dy = Math.min(amount, height / 2);
        return new Rect(x + dx, y + dy, Math.max(0, width - 2 * dx), Math.max(0, height - 2 * dy));
    }
    public Rect intersect(Rect other) {
        int left = Math.max(x, other.x), top = Math.max(y, other.y);
        return new Rect(left, top, Math.max(0, Math.min(right(), other.right()) - left),
                Math.max(0, Math.min(bottom(), other.bottom()) - top));
    }
    @Override public boolean equals(Object obj) {
        if (!(obj instanceof Rect)) return false;
        Rect r = (Rect) obj;
        return x == r.x && y == r.y && width == r.width && height == r.height;
    }
    @Override public int hashCode() { return ((x * 31 + y) * 31 + width) * 31 + height; }
    @Override public String toString() { return x + "," + y + " " + width + "x" + height; }
}
