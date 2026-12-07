package com.sosuisha.domain.service;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import com.sosuisha.domain.exception.ImageComposeException;
import com.sosuisha.domain.exception.UnrecoverableException;
import com.sosuisha.domain.exception.WallpaperException;
import com.sosuisha.domain.model.Monitor;
import com.sosuisha.domain.model.MonitorSettings;
import com.sosuisha.domain.model.WallpaperChange;

/**
 * Changes the wallpapers of the monitors.
 */
public interface WallpaperChanger {
    /**
     * Composes a wallpaper from the source images of the active areas of the
     * monitor and sets it. Nothing changes if no active area has a source image.
     *
     * @param monitor  monitor whose wallpaper is changed
     * @param settings settings of the monitor
     * @return image file that was set as the wallpaper, or empty if nothing changed
     * @throws NullPointerException if monitor or settings is null
     * @throws ImageComposeException if the image cannot be composed
     * @throws WallpaperException if the wallpaper cannot be set
     */
    Optional<Path> change(Monitor monitor, MonitorSettings settings)
        throws ImageComposeException, WallpaperException;

    /**
     * Changes the wallpaper of every connected monitor that has a registered
     * folder in an active area. Each such area gets an image picked at random
     * from its own folder. The other areas keep their images. A monitor
     * without a picked image keeps its wallpaper. The picked images are saved
     * as the source images before the wallpapers are changed from left to right.
     *
     * @return changes from left to right, or an empty list if nothing was picked
     * @throws UnrecoverableException if the settings, the folders or the wallpapers cannot
     *                                be read or written
     */
    List<WallpaperChange> randomizeAll() throws UnrecoverableException;
}
