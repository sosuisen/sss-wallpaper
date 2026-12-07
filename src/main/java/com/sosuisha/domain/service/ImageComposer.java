package com.sosuisha.domain.service;

import java.nio.file.Path;
import java.util.List;

import com.sosuisha.domain.exception.ImageComposeException;
import com.sosuisha.domain.model.AreaSettings;
import com.sosuisha.domain.model.Monitor;

/**
 * Makes a wallpaper image of the exact size of a monitor from source images.
 */
@FunctionalInterface
public interface ImageComposer {
    /**
     * Divides the monitor into columns of the same width, one for each area
     * from left to right. The source image of each area is fitted in its
     * column with the alignment and the fill color of the area. A column of
     * an area without a source image is filled with its fill color. The
     * result is saved as a file.
     *
     * @param monitor monitor that shows the result
     * @param areas   areas from left to right
     * @return file of the composed image
     * @throws NullPointerException if monitor or areas is null
     * @throws IllegalArgumentException if areas is empty
     * @throws ImageComposeException if a source image cannot be read or the result cannot be
     *                               saved
     */
    Path compose(Monitor monitor, List<AreaSettings> areas) throws ImageComposeException;
}
