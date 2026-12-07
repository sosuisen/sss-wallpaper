package com.sosuisha.domain.service;

import java.nio.file.Path;
import java.util.List;

import com.sosuisha.domain.model.AreaSettings;
import com.sosuisha.domain.model.Monitor;

/**
 * An image composer that composes nothing. It returns the source image of the
 * first area that has one, or a file named after the monitor if no area has one.
 */
public class NullImageComposer implements ImageComposer {
    @Override
    public Path compose(Monitor monitor, List<AreaSettings> areas) {
        return areas.stream()
            .flatMap(area -> area.image().stream())
            .findFirst()
            .orElse(Path.of(monitor.id() + ".png"));
    }
}
