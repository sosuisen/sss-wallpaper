package com.sosuisha.repository;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;

import com.sosuisha.domain.exception.RepositoryException;
import com.sosuisha.domain.model.Alignment;
import com.sosuisha.domain.model.Area;
import com.sosuisha.domain.model.AreaSettings;
import com.sosuisha.domain.model.FillColor;
import com.sosuisha.domain.model.MonitorSettings;
import com.sosuisha.domain.repository.MonitorSettingsRepository;

/**
 * Settings repository that saves the settings in a properties file. Each key
 * is the monitor id followed by the name of the setting, such as
 * {@code <id>.folder}. The settings of the halves have the name of the half
 * before the name of the setting, such as {@code <id>.left.folder}.
 */
public class PropertiesMonitorSettingsRepository implements MonitorSettingsRepository {
    private static final String SPLIT = ".split";
    private static final String FOLDER = ".folder";
    private static final String IMAGE = ".image";
    private static final String ALIGNMENT = ".alignment";
    private static final String FILL_COLOR = ".fill";

    private final Path file;

    /**
     * Creates the repository.
     *
     * @param file properties file to save the settings in. Its parent folder is
     *             created when the settings are saved.
     * @throws NullPointerException if file is null
     */
    public PropertiesMonitorSettingsRepository(Path file) {
        this.file = Objects.requireNonNull(file, "file must not be null");
    }

    @Override
    public Map<String, MonitorSettings> load() throws RepositoryException {
        if (!Files.exists(file)) { return Map.of(); }
        var properties = new Properties();
        try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException e) {
            throw new RepositoryException("Cannot read the settings file: " + file, e);
        }
        var settings = new HashMap<String, MonitorSettings>();
        for (var key : properties.stringPropertyNames()) {
            // Every monitor has an alignment of the whole area, so these keys list the monitors.
            if (key.endsWith(ALIGNMENT) && !isKeyOfHalf(key)) {
                var monitorId = key.substring(0, key.length() - ALIGNMENT.length());
                settings.put(monitorId, toSettings(properties, monitorId));
            }
        }
        return Map.copyOf(settings);
    }

    @Override
    public void save(Map<String, MonitorSettings> settings) throws RepositoryException {
        Objects.requireNonNull(settings, "settings must not be null");
        var properties = new Properties();
        settings.forEach((monitorId, monitor) -> {
            properties.setProperty(monitorId + SPLIT, String.valueOf(monitor.split()));
            for (var area : Area.values()) {
                putArea(properties, monitorId + infix(area), monitor.area(area));
            }
        });
        try {
            // An absolute path of a file always has a parent.
            Files.createDirectories(Objects.requireNonNull(file.toAbsolutePath().getParent()));
            try (var writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                properties.store(writer, "Settings of sss-wallpaper by monitor id");
            }
        } catch (IOException e) {
            throw new RepositoryException("Cannot write the settings file: " + file, e);
        }
    }

    private static boolean isKeyOfHalf(String key) {
        return key.endsWith(infix(Area.LEFT) + ALIGNMENT)
            || key.endsWith(infix(Area.RIGHT) + ALIGNMENT);
    }

    private static String infix(Area area) {
        return switch (area) {
            // The whole area has no infix, so files saved before the split was added still load.
            case WHOLE -> "";
            case LEFT -> ".left";
            case RIGHT -> ".right";
        };
    }

    private static void putArea(Properties properties, String prefix, AreaSettings area) {
        area.folder().ifPresent(f -> properties.setProperty(prefix + FOLDER, f.toString()));
        area.image().ifPresent(i -> properties.setProperty(prefix + IMAGE, i.toString()));
        properties.setProperty(prefix + ALIGNMENT, area.alignment().name());
        properties.setProperty(prefix + FILL_COLOR, area.fillColor().name());
    }

    private MonitorSettings toSettings(Properties properties, String monitorId) {
        try {
            return new MonitorSettings(
                // Files saved before the split was added have no split.
                toSplit(properties.getProperty(monitorId + SPLIT, "false")),
                toArea(properties, monitorId + infix(Area.WHOLE)),
                toArea(properties, monitorId + infix(Area.LEFT)),
                toArea(properties, monitorId + infix(Area.RIGHT))
            );
        } catch (IllegalArgumentException e) {
            // An unknown enum name or a path that is not valid on this PC.
            throw new RepositoryException(
                "Broken setting of monitor " + monitorId + " in " + file, e
            );
        }
    }

    private static boolean toSplit(String value) {
        return switch (value) {
            case "true" -> true;
            case "false" -> false;
            default -> throw new IllegalArgumentException("Not a boolean: " + value);
        };
    }

    private static AreaSettings toArea(Properties properties, String prefix) {
        return new AreaSettings(
            Optional.ofNullable(properties.getProperty(prefix + FOLDER)).map(Path::of),
            Optional.ofNullable(properties.getProperty(prefix + IMAGE)).map(Path::of),
            // The halves of files saved before the split was added have no settings.
            Optional.ofNullable(properties.getProperty(prefix + ALIGNMENT))
                .map(Alignment::valueOf)
                .orElse(AreaSettings.DEFAULT.alignment()),
            // Files saved before the fill color was added have no fill color.
            Optional.ofNullable(properties.getProperty(prefix + FILL_COLOR))
                .map(FillColor::valueOf)
                .orElse(AreaSettings.DEFAULT.fillColor())
        );
    }
}
