package com.sosuisha.domain.model;

import java.nio.file.Path;
import java.util.Objects;

/**
 * A wallpaper that was changed on a monitor.
 *
 * @param monitorId id of the monitor
 * @param settings  settings of the monitor that the wallpaper was made from
 * @param wallpaper image file that was set as the wallpaper
 */
public record WallpaperChange(String monitorId, MonitorSettings settings, Path wallpaper) {
    /**
     * Creates a wallpaper change.
     *
     * @throws NullPointerException if any argument is null
     */
    public WallpaperChange {
        Objects.requireNonNull(monitorId, "monitorId must not be null");
        Objects.requireNonNull(settings, "settings must not be null");
        Objects.requireNonNull(wallpaper, "wallpaper must not be null");
    }
}
