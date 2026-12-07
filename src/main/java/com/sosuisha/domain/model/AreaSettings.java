package com.sosuisha.domain.model;

import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

/**
 * Settings of one area of a monitor that the app keeps between runs.
 *
 * @param folder    image folder registered for the area
 * @param image     source image of the area, before it is fitted
 * @param alignment horizontal position of the fitted image in the area
 * @param fillColor color of the part of the area that the fitted image does not cover
 */
public record AreaSettings(
    Optional<Path> folder, Optional<Path> image, Alignment alignment, FillColor fillColor) {
    /** Settings of an area that the user has not touched yet. */
    public static final AreaSettings DEFAULT =
        new AreaSettings(Optional.empty(), Optional.empty(), Alignment.LEFT, FillColor.WHITE);

    /**
     * Creates the settings.
     *
     * @throws NullPointerException if any component is null
     */
    public AreaSettings {
        Objects.requireNonNull(folder, "folder must not be null");
        Objects.requireNonNull(image, "image must not be null");
        Objects.requireNonNull(alignment, "alignment must not be null");
        Objects.requireNonNull(fillColor, "fillColor must not be null");
    }

    /**
     * Returns the settings with another source image.
     *
     * @param newImage source image of the area
     * @return settings with the new source image
     * @throws NullPointerException if newImage is null
     */
    public AreaSettings withImage(Optional<Path> newImage) {
        return new AreaSettings(folder, newImage, alignment, fillColor);
    }
}
