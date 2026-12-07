package com.sosuisha.service;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import com.sosuisha.domain.exception.ImageComposeException;
import com.sosuisha.domain.exception.UnrecoverableException;
import com.sosuisha.domain.exception.WallpaperException;
import com.sosuisha.domain.model.Monitor;
import com.sosuisha.domain.model.MonitorSettings;
import com.sosuisha.domain.model.WallpaperChange;
import com.sosuisha.domain.repository.MonitorSettingsRepository;
import com.sosuisha.domain.service.ImageComposer;
import com.sosuisha.domain.service.ImagePicker;
import com.sosuisha.domain.service.WallpaperChanger;
import com.sosuisha.domain.service.WallpaperService;

/**
 * Wallpaper changer that composes an image of the monitor size and sets it as the wallpaper.
 */
public class ComposingWallpaperChanger implements WallpaperChanger {
    private final WallpaperService wallpaperService;
    private final ImageComposer imageComposer;
    private final ImagePicker imagePicker;
    private final MonitorSettingsRepository settingsRepository;

    /**
     * Creates the changer.
     *
     * @param wallpaperService   service that reads the monitors and sets the wallpapers
     * @param imageComposer      composer that fits the images in a monitor
     * @param imagePicker        picker that chooses an image from a registered folder
     * @param settingsRepository repository of the settings of each monitor
     * @throws NullPointerException if any argument is null
     */
    public ComposingWallpaperChanger(
        WallpaperService wallpaperService, ImageComposer imageComposer, ImagePicker imagePicker,
        MonitorSettingsRepository settingsRepository) {
        this.wallpaperService =
            Objects.requireNonNull(wallpaperService, "wallpaperService must not be null");
        this.imageComposer =
            Objects.requireNonNull(imageComposer, "imageComposer must not be null");
        this.imagePicker = Objects.requireNonNull(imagePicker, "imagePicker must not be null");
        this.settingsRepository =
            Objects.requireNonNull(settingsRepository, "settingsRepository must not be null");
    }

    @Override
    public Optional<Path> change(Monitor monitor, MonitorSettings settings)
        throws ImageComposeException, WallpaperException {
        Objects.requireNonNull(monitor, "monitor must not be null");
        Objects.requireNonNull(settings, "settings must not be null");
        var areas = settings.activeAreas().stream().map(settings::area).toList();
        if (areas.stream().allMatch(area -> area.image().isEmpty())) { return Optional.empty(); }
        var composed = imageComposer.compose(monitor, areas);
        wallpaperService.setWallpaper(monitor.id(), composed);
        return Optional.of(composed);
    }

    @Override
    public List<WallpaperChange> randomizeAll() throws UnrecoverableException {
        var settings = settingsRepository.load();
        var picks = pickImages(leftToRight(wallpaperService.listMonitors()), settings);
        if (picks.isEmpty()) { return List.of(); }
        settingsRepository.save(withPicks(settings, picks));
        return picks.stream()
            .flatMap(
                pick -> change(pick.monitor(), pick.settings())
                    .map(
                        wallpaper -> new WallpaperChange(
                            pick.monitor().id(), pick.settings(), wallpaper
                        )
                    )
                    .stream()
            )
            .toList();
    }

    private record Pick(Monitor monitor, MonitorSettings settings) {
    }

    private static List<Monitor> leftToRight(List<Monitor> monitors) {
        return monitors.stream().sorted(Monitor.LEFT_TO_RIGHT).toList();
    }

    private List<Pick> pickImages(List<Monitor> monitors, Map<String, MonitorSettings> settings) {
        return monitors.stream()
            .flatMap(
                monitor -> Optional.ofNullable(settings.get(monitor.id()))
                    .flatMap(this::pickImages)
                    .map(picked -> new Pick(monitor, picked))
                    .stream()
            )
            .toList();
    }

    /**
     * Picks a new image for each active area that has a folder.
     *
     * @return settings with the picked images, or empty if no image was picked
     */
    private Optional<MonitorSettings> pickImages(MonitorSettings settings) {
        var updated = settings;
        // Not found by comparing the settings, because a folder with one
        // image picks the current image again, and that is still a pick.
        var anyPicked = false;
        for (var area : settings.activeAreas()) {
            var current = settings.area(area);
            var image =
                current.folder().flatMap(folder -> imagePicker.pick(folder, current.image()));
            if (image.isPresent()) {
                updated = updated.with(area, current.withImage(image));
                anyPicked = true;
            }
        }
        return anyPicked ? Optional.of(updated) : Optional.empty();
    }

    private static Map<String, MonitorSettings> withPicks(
        Map<String, MonitorSettings> settings, List<Pick> picks) {
        var updated = new HashMap<>(settings);
        for (var pick : picks) {
            updated.put(pick.monitor().id(), pick.settings());
        }
        return Map.copyOf(updated);
    }
}
