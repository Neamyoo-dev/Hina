package com.hinaclient.hina.ui.hud;

/** Places a HUD widget relative to its nearest screen sides, in scaled GUI units. */
public final class HudPlacement {
    public record Bounds(float x, float y, float width, float height) {
        public float right() { return x + width; }
        public float bottom() { return y + height; }

        public boolean contains(double px, double py) {
            return px >= x && px < right() && py >= y && py < bottom();
        }
    }

    public record Position(boolean right, boolean bottom, float xInset, float yInset) {}

    private final Position defaults;
    private Position position;
    private boolean legacyPending;
    private float legacyX, legacyY;

    public HudPlacement(boolean right, boolean bottom, float xInset, float yInset) {
        defaults = new Position(right, bottom, nonNegative(xInset), nonNegative(yInset));
        position = defaults;
    }

    public Bounds resolve(float viewWidth, float viewHeight, float widgetWidth, float widgetHeight) {
        float vw = nonNegative(viewWidth), vh = nonNegative(viewHeight);
        float width = Math.min(nonNegative(widgetWidth), vw), height = Math.min(nonNegative(widgetHeight), vh);
        float spaceX = vw - width, spaceY = vh - height;
        if (legacyPending && width > 0f && height > 0f) {
            position = anchor(legacyX, legacyY, spaceX, spaceY);
            legacyPending = false;
        }
        float x = Math.min(position.xInset(), spaceX);
        float y = Math.min(position.yInset(), spaceY);
        return new Bounds(position.right() ? spaceX - x : x, position.bottom() ? spaceY - y : y, width, height);
    }

    public boolean moveTo(float x, float y, float widgetWidth, float widgetHeight, float viewWidth, float viewHeight) {
        if (!Float.isFinite(x) || !Float.isFinite(y) || nonNegative(viewWidth) == 0f || nonNegative(viewHeight) == 0f) {
            return false;
        }
        Bounds current = resolve(viewWidth, viewHeight, widgetWidth, widgetHeight);
        float spaceX = viewWidth - current.width(), spaceY = viewHeight - current.height();
        // Preserve an axis that can't move, for example while editing after shrinking the window.
        Position next = anchor(x, y, spaceX, spaceY);
        boolean moveX = Math.abs(Math.clamp(x, 0f, spaceX) - current.x()) >= 0.01f;
        boolean moveY = Math.abs(Math.clamp(y, 0f, spaceY) - current.y()) >= 0.01f;
        if (!moveX && !moveY) return false;
        position = new Position(moveX ? next.right() : position.right(), moveY ? next.bottom() : position.bottom(),
                moveX ? next.xInset() : position.xInset(), moveY ? next.yInset() : position.yInset());
        return true;
    }

    public boolean reset() {
        boolean changed = legacyPending || !position.equals(defaults);
        legacyPending = false;
        position = defaults;
        return changed;
    }

    public void loadPosition(Position saved) {
        legacyPending = false;
        position = new Position(saved.right(), saved.bottom(), nonNegative(saved.xInset()), nonNegative(saved.yInset()));
    }

    /** The old editor stored an absolute top-left point. Resolve it once the widget has a size. */
    public void importLegacy(double x, double y) {
        if (!Float.isFinite((float) x) || !Float.isFinite((float) y)) return;
        legacyX = (float) x;
        legacyY = (float) y;
        legacyPending = true;
    }

    public Position getPosition() {
        return position;
    }

    public boolean hasPendingLegacyPosition() {
        return legacyPending;
    }

    private static Position anchor(float x, float y, float spaceX, float spaceY) {
        float clampedX = Math.clamp(x, 0f, spaceX);
        float clampedY = Math.clamp(y, 0f, spaceY);
        boolean right = clampedX > spaceX * 0.5f;
        boolean bottom = clampedY > spaceY * 0.5f;
        return new Position(right, bottom, right ? spaceX - clampedX : clampedX, bottom ? spaceY - clampedY : clampedY);
    }

    private static float nonNegative(float value) {
        return Float.isFinite(value) ? Math.max(0f, value) : 0f;
    }
}
