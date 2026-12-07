package com.sosuisha.presentation.screens.monitors;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import com.sosuisha.domain.model.Alignment;
import com.sosuisha.domain.model.Area;
import com.sosuisha.domain.model.AreaSettings;
import com.sosuisha.domain.model.FillColor;
import com.sosuisha.domain.model.ImageFiles;
import com.sosuisha.domain.model.Monitor;
import com.sosuisha.domain.model.MonitorSettings;
import com.sosuisha.domain.repository.MonitorSettingsRepository;
import com.sosuisha.domain.service.FolderOpener;
import com.sosuisha.domain.service.ImagePicker;
import com.sosuisha.domain.service.WallpaperChanger;
import com.sosuisha.domain.service.WallpaperService;

import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ObservableBooleanValue;
import javafx.beans.value.ObservableValue;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/**
 * View model of the monitors screen. A monitor shows one image on the whole
 * screen, or two images side by side when it is split. Each {@link Area} of
 * a monitor has its own folder, source image, alignment and fill color.
 */
public class MonitorsViewModel {
    /** Total width of all the frames that the view can show without scrolling. */
    static final double MAX_FRAMES_WIDTH = 960;
    // Frames larger than this look out of proportion to the window.
    private static final double MAX_SCALE = 1.0 / 8;

    private final WallpaperService wallpaperService;
    private final WallpaperChanger wallpaperChanger;
    private final ImagePicker imagePicker;
    private final MonitorSettingsRepository settingsRepository;
    private final FolderOpener folderOpener;
    private final ObservableList<Monitor> monitors = FXCollections.observableArrayList();
    private final ObservableList<Monitor> readOnlyMonitors =
        FXCollections.unmodifiableObservableList(monitors);
    // The size of a monitor is needed to remake its wallpaper, so every
    // monitor that this view model has seen is kept by id.
    private final Map<String, Monitor> knownMonitors = new HashMap<>();
    private final Map<String, BooleanProperty> splits = new HashMap<>();
    private final Map<AreaKey, ObjectProperty<Alignment>> alignments = new HashMap<>();
    private final Map<AreaKey, ObjectProperty<FillColor>> fillColors = new HashMap<>();
    private final Map<AreaKey, ReadOnlyObjectWrapper<Optional<Path>>> folders = new HashMap<>();
    private final Map<AreaKey, ObjectProperty<Optional<Path>>> sourceImages = new HashMap<>();
    private final Map<String, ReadOnlyObjectWrapper<Optional<Path>>> wallpapers =
        new HashMap<>();
    private double frameScale = MAX_SCALE;
    // While the saved settings are restored, a changed setting must not
    // remake the wallpaper or save the settings that are only half restored.
    private boolean restoring = false;

    private record AreaKey(String monitorId, Area area) {
    }

    /**
     * Creates the view model.
     *
     * @param wallpaperService   service that reads the monitors and their current wallpapers
     * @param wallpaperChanger   changer that makes and sets the wallpapers
     * @param imagePicker        picker that chooses an image from a dropped folder
     * @param settingsRepository repository of the settings of each monitor
     * @param folderOpener       opener that shows the location of a wallpaper source
     * @throws NullPointerException if any argument is null
     */
    public MonitorsViewModel(
        WallpaperService wallpaperService, WallpaperChanger wallpaperChanger,
        ImagePicker imagePicker,
        MonitorSettingsRepository settingsRepository, FolderOpener folderOpener) {
        this.wallpaperService =
            Objects.requireNonNull(wallpaperService, "wallpaperService must not be null");
        this.wallpaperChanger =
            Objects.requireNonNull(wallpaperChanger, "wallpaperChanger must not be null");
        this.imagePicker = Objects.requireNonNull(imagePicker, "imagePicker must not be null");
        this.settingsRepository =
            Objects.requireNonNull(settingsRepository, "settingsRepository must not be null");
        this.folderOpener = Objects.requireNonNull(folderOpener, "folderOpener must not be null");
    }

    /**
     * Returns the monitors from left to right.
     *
     * @return read-only list of the monitors
     */
    public ObservableList<Monitor> getMonitors() {
        return readOnlyMonitors;
    }

    /**
     * Returns whether a monitor is split into the left and right halves. The
     * default is false. Changing it saves the settings and remakes the
     * wallpaper from the source images of the areas of the new mode.
     *
     * @param monitor monitor of the split
     * @return split property of the monitor
     * @throws NullPointerException if monitor is null
     */
    public BooleanProperty splitProperty(Monitor monitor) {
        Objects.requireNonNull(monitor, "monitor must not be null");
        knownMonitors.put(monitor.id(), monitor);
        return split(monitor.id());
    }

    /**
     * Returns the areas of a monitor that make its wallpaper, from left to
     * right. It follows the split of the monitor.
     *
     * @param monitor monitor of the areas
     * @return the whole area, or the left and right areas if the monitor is split
     * @throws NullPointerException if monitor is null
     */
    public ObservableValue<List<Area>> activeAreasProperty(Monitor monitor) {
        Objects.requireNonNull(monitor, "monitor must not be null");
        return splitProperty(monitor).map(split -> MonitorSettings.activeAreas(split));
    }

    /**
     * Returns the alignment of the image in an area of a monitor. The default
     * is {@link Alignment#LEFT}. Changing it saves the settings, and remakes
     * the wallpaper if the area is in use.
     *
     * @param monitor monitor of the alignment
     * @param area    area of the alignment
     * @return alignment property of the area
     * @throws NullPointerException if monitor or area is null
     */
    public ObjectProperty<Alignment> alignmentProperty(Monitor monitor, Area area) {
        Objects.requireNonNull(monitor, "monitor must not be null");
        Objects.requireNonNull(area, "area must not be null");
        knownMonitors.put(monitor.id(), monitor);
        return alignment(new AreaKey(monitor.id(), area));
    }

    /**
     * Returns the color that fills the part of an area of a monitor that the
     * image does not cover. The default is {@link FillColor#WHITE}. Changing
     * it saves the settings, and remakes the wallpaper if the area is in use.
     *
     * @param monitor monitor of the fill color
     * @param area    area of the fill color
     * @return fill color property of the area
     * @throws NullPointerException if monitor or area is null
     */
    public ObjectProperty<FillColor> fillColorProperty(Monitor monitor, Area area) {
        Objects.requireNonNull(monitor, "monitor must not be null");
        Objects.requireNonNull(area, "area must not be null");
        knownMonitors.put(monitor.id(), monitor);
        return fillColor(new AreaKey(monitor.id(), area));
    }

    /**
     * Returns the name that tells where the image of an area comes from. It is
     * the name of the registered folder. Without a folder, it is the file name
     * of the source image. It is empty if the area has neither.
     *
     * @param monitor monitor of the source
     * @param area    area of the source
     * @return source name of the area
     * @throws NullPointerException if monitor or area is null
     */
    public ObservableValue<String> sourceNameProperty(Monitor monitor, Area area) {
        Objects.requireNonNull(monitor, "monitor must not be null");
        Objects.requireNonNull(area, "area must not be null");
        var key = new AreaKey(monitor.id(), area);
        var folder = folder(key);
        var image = sourceImage(key);
        return Bindings.createStringBinding(
            () -> folder.get().or(image::get).map(MonitorsViewModel::fileName).orElse(""),
            folder, image
        );
    }

    /**
     * Returns whether the location of the image source of an area can be
     * opened. It is true when the area has a registered folder or a source image.
     *
     * @param monitor monitor of the location
     * @param area    area of the location
     * @return whether the location can be opened
     * @throws NullPointerException if monitor or area is null
     */
    public ObservableBooleanValue canOpenLocationProperty(Monitor monitor, Area area) {
        Objects.requireNonNull(monitor, "monitor must not be null");
        Objects.requireNonNull(area, "area must not be null");
        var key = new AreaKey(monitor.id(), area);
        return Bindings.createBooleanBinding(
            () -> location(key).isPresent(), folder(key), sourceImage(key)
        );
    }

    /**
     * Opens the location of the image source of an area in the file manager.
     * It is the registered folder, or the folder of the source image when no
     * folder is registered. Nothing is opened if the area has neither.
     *
     * @param monitor monitor of the location
     * @param area    area of the location
     * @throws NullPointerException if monitor or area is null
     * @throws com.sosuisha.domain.exception.FolderOpenException if the folder cannot be opened
     */
    public void openLocation(Monitor monitor, Area area) {
        Objects.requireNonNull(monitor, "monitor must not be null");
        Objects.requireNonNull(area, "area must not be null");
        location(new AreaKey(monitor.id(), area)).ifPresent(folderOpener::open);
    }

    /**
     * Returns the current wallpaper of a monitor.
     *
     * @param monitor monitor of the wallpaper
     * @return wallpaper property of the monitor. It is empty if the monitor has no wallpaper.
     * @throws NullPointerException if monitor is null
     */
    public ReadOnlyObjectProperty<Optional<Path>> wallpaperProperty(Monitor monitor) {
        Objects.requireNonNull(monitor, "monitor must not be null");
        return wallpaper(monitor.id()).getReadOnlyProperty();
    }

    /**
     * Returns the size of the frame that shows a monitor. All the frames use
     * the same scale, so they keep the size ratio and the direction of the
     * monitors. The scale is updated when the monitors are loaded.
     *
     * @param monitor monitor of the frame
     * @return size of the frame
     * @throws NullPointerException if monitor is null
     */
    public FrameSize frameSize(Monitor monitor) {
        Objects.requireNonNull(monitor, "monitor must not be null");
        return new FrameSize(monitor.width() * frameScale, monitor.height() * frameScale);
    }

    /**
     * Loads the monitors from the service and sorts them from left to right.
     * The current wallpaper and the saved settings of each monitor are loaded
     * too. Loading does not change any wallpaper. If the saved settings
     * cannot be read, the monitors are still loaded with the default settings.
     *
     * @throws com.sosuisha.domain.exception.RepositoryException if the saved settings cannot be
     *                                                           read
     */
    public void loadMonitors() {
        var loaded = wallpaperService.listMonitors().stream()
            .sorted(Monitor.LEFT_TO_RIGHT)
            .toList();
        for (var monitor : loaded) {
            knownMonitors.put(monitor.id(), monitor);
            wallpaper(monitor.id()).set(wallpaperService.getWallpaper(monitor.id()));
        }
        try {
            restoreSettings(settingsRepository.load());
        } finally {
            // The view builds the frames when the list changes, so the scale and
            // the states of the frames must be ready before it. A broken settings
            // file must not leave the screen without frames.
            frameScale = scaleToFit(loaded);
            monitors.setAll(loaded);
        }
    }

    /**
     * Handles the files dropped on an area of a monitor. The first folder or
     * image file decides what happens. A folder is registered as the image
     * folder of the area, and an image picked from it becomes the source
     * image of the area. An image file becomes the source image of the area,
     * and the folder of the area is unregistered. The wallpaper is remade if
     * the area is in use. Nothing happens if neither is dropped. The settings
     * are saved after a change.
     *
     * @param monitor monitor whose frame received the files
     * @param area    area of the frame that received the files
     * @param files   dropped files
     * @throws NullPointerException if monitor, area or files is null
     */
    public void dropFiles(Monitor monitor, Area area, List<Path> files) {
        Objects.requireNonNull(monitor, "monitor must not be null");
        Objects.requireNonNull(area, "area must not be null");
        Objects.requireNonNull(files, "files must not be null");
        knownMonitors.put(monitor.id(), monitor);
        var key = new AreaKey(monitor.id(), area);
        for (var file : files) {
            // The steps that can fail come first, so a failure leaves the
            // settings as they were.
            if (Files.isDirectory(file)) {
                var picked = imagePicker.pick(file);
                if (picked.isPresent()) {
                    applyWallpaper(
                        monitor, area, new AreaSettings(
                            Optional.of(file), picked, alignment(key).get(), fillColor(key).get()
                        )
                    );
                }
                folder(key).set(Optional.of(file));
                picked.ifPresent(image -> sourceImage(key).set(Optional.of(image)));
                saveSettings();
                return;
            }
            if (ImageFiles.hasImageExtension(file)) {
                // A folder left registered would replace the dropped image on the next randomize.
                applyWallpaper(
                    monitor, area, new AreaSettings(
                        Optional.empty(), Optional.of(file), alignment(key).get(),
                        fillColor(key).get()
                    )
                );
                folder(key).set(Optional.empty());
                sourceImage(key).set(Optional.of(file));
                saveSettings();
                return;
            }
        }
    }

    /**
     * Changes the wallpaper of every connected monitor that has a registered
     * folder in an area in use. Each such area gets an image picked at random
     * from its own folder. The other areas and monitors keep their images.
     * The picked images become the source images.
     */
    public void randomizeAll() {
        for (var change : wallpaperChanger.randomizeAll()) {
            for (var area : Area.values()) {
                sourceImage(new AreaKey(change.monitorId(), area))
                    .set(change.settings().area(area).image());
            }
            wallpaper(change.monitorId()).set(Optional.of(change.wallpaper()));
        }
    }

    private static double scaleToFit(List<Monitor> monitors) {
        int totalWidth = monitors.stream().mapToInt(Monitor::width).sum();
        // Without monitors, the division gives Infinity and MAX_SCALE is used.
        return Math.min(MAX_SCALE, MAX_FRAMES_WIDTH / totalWidth);
    }

    private void restoreSettings(Map<String, MonitorSettings> saved) {
        restoring = true;
        try {
            saved.forEach((monitorId, settings) -> {
                split(monitorId).set(settings.split());
                for (var area : Area.values()) {
                    var key = new AreaKey(monitorId, area);
                    var areaSettings = settings.area(area);
                    folder(key).set(areaSettings.folder());
                    sourceImage(key).set(areaSettings.image());
                    alignment(key).set(areaSettings.alignment());
                    fillColor(key).set(areaSettings.fillColor());
                }
            });
        } finally {
            restoring = false;
        }
    }

    private void saveSettings() {
        var ids = new HashSet<String>(splits.keySet());
        for (var keys : List.of(
            alignments.keySet(), fillColors.keySet(), folders.keySet(), sourceImages.keySet()
        )) {
            keys.forEach(key -> ids.add(key.monitorId()));
        }
        var settings = new HashMap<String, MonitorSettings>();
        for (var id : ids) {
            settings.put(id, settingsOf(id));
        }
        settingsRepository.save(Map.copyOf(settings));
    }

    private MonitorSettings settingsOf(String monitorId) {
        return new MonitorSettings(
            split(monitorId).get(), areaSettingsOf(new AreaKey(monitorId, Area.WHOLE)),
            areaSettingsOf(new AreaKey(monitorId, Area.LEFT)),
            areaSettingsOf(new AreaKey(monitorId, Area.RIGHT))
        );
    }

    private AreaSettings areaSettingsOf(AreaKey key) {
        return new AreaSettings(
            folder(key).get(), sourceImage(key).get(), alignment(key).get(), fillColor(key).get()
        );
    }

    private BooleanProperty split(String monitorId) {
        return splits.computeIfAbsent(monitorId, _ -> {
            var split = new SimpleBooleanProperty(false);
            split.subscribe((_, _) -> {
                if (restoring) { return; }
                saveSettings();
                remakeWallpaper(monitorId);
            });
            return split;
        });
    }

    private ObjectProperty<Alignment> alignment(AreaKey key) {
        return setting(alignments, key, AreaSettings.DEFAULT.alignment());
    }

    private ObjectProperty<FillColor> fillColor(AreaKey key) {
        return setting(fillColors, key, AreaSettings.DEFAULT.fillColor());
    }

    private <T> ObjectProperty<T> setting(
        Map<AreaKey, ObjectProperty<T>> settings, AreaKey key, T initialValue) {
        return settings.computeIfAbsent(key, _ -> {
            var setting = new SimpleObjectProperty<>(initialValue);
            setting.subscribe((_, _) -> {
                if (restoring) { return; }
                saveSettings();
                // A change of an area that is not in use does not show on the wallpaper.
                if (settingsOf(key.monitorId()).activeAreas().contains(key.area())) {
                    remakeWallpaper(key.monitorId());
                }
            });
            return setting;
        });
    }

    private void remakeWallpaper(String monitorId) {
        // Only the methods that take a Monitor change a setting, and they
        // register the monitor first.
        var monitor = Objects.requireNonNull(knownMonitors.get(monitorId));
        wallpaperChanger.change(monitor, settingsOf(monitorId))
            .ifPresent(changed -> wallpaper(monitorId).set(Optional.of(changed)));
    }

    private ReadOnlyObjectWrapper<Optional<Path>> folder(AreaKey key) {
        return folders.computeIfAbsent(key, _ -> new ReadOnlyObjectWrapper<>(Optional.empty()));
    }

    private ObjectProperty<Optional<Path>> sourceImage(AreaKey key) {
        return sourceImages.computeIfAbsent(key, _ -> new SimpleObjectProperty<>(Optional.empty()));
    }

    private Optional<Path> location(AreaKey key) {
        return folder(key).get()
            .or(
                () -> sourceImage(key).get()
                    .flatMap(image -> Optional.ofNullable(image.getParent()))
            );
    }

    private static String fileName(Path path) {
        var name = path.getFileName();
        // A drive root such as C:\ has no file name.
        return name == null ? path.toString() : name.toString();
    }

    private ReadOnlyObjectWrapper<Optional<Path>> wallpaper(String monitorId) {
        return wallpapers
            .computeIfAbsent(monitorId, _ -> new ReadOnlyObjectWrapper<>(Optional.empty()));
    }

    /**
     * Remakes the wallpaper with new settings of an area, if the area is in use.
     */
    private void applyWallpaper(Monitor monitor, Area area, AreaSettings areaSettings) {
        var settings = settingsOf(monitor.id()).with(area, areaSettings);
        if (!settings.activeAreas().contains(area)) { return; }
        wallpaperChanger.change(monitor, settings)
            .ifPresent(changed -> wallpaper(monitor.id()).set(Optional.of(changed)));
    }
}
