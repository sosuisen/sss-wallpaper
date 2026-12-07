package com.sosuisha.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * Settings of one monitor that the app keeps between runs. A monitor shows
 * one image on the whole screen, or two images side by side when it is
 * split. The settings of all three areas are kept, so switching the split
 * brings back the images of the other mode.
 *
 * @param split whether the monitor is split into the left and right halves
 * @param whole settings of the whole monitor, used when it is not split
 * @param left  settings of the left half, used when it is split
 * @param right settings of the right half, used when it is split
 */
public record MonitorSettings(
    boolean split, AreaSettings whole, AreaSettings left, AreaSettings right) {
    /** Settings of a monitor that the user has not touched yet. */
    public static final MonitorSettings DEFAULT = new MonitorSettings(
        false, AreaSettings.DEFAULT, AreaSettings.DEFAULT, AreaSettings.DEFAULT
    );

    /**
     * Creates the settings.
     *
     * @throws NullPointerException if whole, left or right is null
     */
    public MonitorSettings {
        Objects.requireNonNull(whole, "whole must not be null");
        Objects.requireNonNull(left, "left must not be null");
        Objects.requireNonNull(right, "right must not be null");
    }

    /**
     * Returns the areas that make the wallpaper, from left to right.
     *
     * @return the whole area, or the left and right areas if the monitor is split
     */
    public List<Area> activeAreas() {
        return activeAreas(split);
    }

    /**
     * Returns the areas that make the wallpaper of a monitor, from left to right.
     *
     * @param split whether the monitor is split
     * @return the whole area, or the left and right areas if the monitor is split
     */
    public static List<Area> activeAreas(boolean split) {
        return split ? List.of(Area.LEFT, Area.RIGHT) : List.of(Area.WHOLE);
    }

    /**
     * Returns the settings of an area.
     *
     * @param area area of the settings
     * @return settings of the area
     * @throws NullPointerException if area is null
     */
    public AreaSettings area(Area area) {
        Objects.requireNonNull(area, "area must not be null");
        return switch (area) {
            case WHOLE -> whole;
            case LEFT -> left;
            case RIGHT -> right;
        };
    }

    /**
     * Returns the settings with the settings of one area replaced.
     *
     * @param area     area to replace
     * @param settings new settings of the area
     * @return settings with the area replaced
     * @throws NullPointerException if area or settings is null
     */
    public MonitorSettings with(Area area, AreaSettings settings) {
        Objects.requireNonNull(area, "area must not be null");
        Objects.requireNonNull(settings, "settings must not be null");
        return switch (area) {
            case WHOLE -> new MonitorSettings(split, settings, left, right);
            case LEFT -> new MonitorSettings(split, whole, settings, right);
            case RIGHT -> new MonitorSettings(split, whole, left, settings);
        };
    }

    /**
     * Returns the settings with the split changed.
     *
     * @param newSplit whether the monitor is split
     * @return settings with the new split
     */
    public MonitorSettings withSplit(boolean newSplit) {
        return new MonitorSettings(newSplit, whole, left, right);
    }
}
