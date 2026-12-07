package com.sosuisha.domain.service;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import com.sosuisha.domain.model.Monitor;
import com.sosuisha.domain.model.MonitorSettings;
import com.sosuisha.domain.model.WallpaperChange;

/**
 * A wallpaper changer that changes nothing. Tests override the methods they need.
 */
public class NullWallpaperChanger implements WallpaperChanger {
    @Override
    public Optional<Path> change(Monitor monitor, MonitorSettings settings) {
        return Optional.empty();
    }

    @Override
    public List<WallpaperChange> randomizeAll() {
        return List.of();
    }
}
