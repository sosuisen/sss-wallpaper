package com.sosuisha.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.sosuisha.domain.model.Alignment;
import com.sosuisha.domain.model.FillColor;
import com.sosuisha.domain.model.Monitor;
import com.sosuisha.domain.model.Area;
import com.sosuisha.domain.model.AreaSettings;
import com.sosuisha.domain.model.MonitorSettings;
import com.sosuisha.domain.model.WallpaperChange;
import com.sosuisha.domain.repository.MonitorSettingsRepository;
import com.sosuisha.domain.repository.NullMonitorSettingsRepository;
import com.sosuisha.domain.service.ImageComposer;
import com.sosuisha.domain.service.ImagePicker;
import com.sosuisha.domain.service.NullWallpaperService;
import com.sosuisha.domain.service.WallpaperService;

class ComposingWallpaperChangerTest {
    private static final Monitor LEFT_MONITOR = new Monitor("left", 0, 0, 1920, 1080);
    private static final Monitor RIGHT_MONITOR = new Monitor("right", 1920, 0, 1080, 1920);

    // Names the composed file after its inputs, so a test can see what was composed.
    private static final ImageComposer NAMING_COMPOSER =
        (monitor, areas) -> Path.of(
            areas.stream()
                .map(
                    area -> area.image().map(image -> image.getFileName().toString())
                        .orElse("none") + "@" + monitor.width() + "x" + monitor.height() + "-"
                        + area.alignment() + "-" + area.fillColor()
                )
                .collect(Collectors.joining("+"))
        );

    private static final ImagePicker PICK_RANDOM_PNG =
        (folder, _) -> Optional.of(folder.resolve("random.png"));

    @Test
    @DisplayName("壁紙を変えると、モニターの大きさと寄せ方と埋める色で合成した画像が設定され、その画像が返る")
    void changing_sets_and_returns_the_image_composed_for_the_monitor_alignment_and_fill_color() {
        var events = new ArrayList<String>();
        var changer = new ComposingWallpaperChanger(
            recordingService(events), NAMING_COMPOSER, PICK_RANDOM_PNG,
            new NullMonitorSettingsRepository()
        );

        var wallpaper =
            changer.change(
                LEFT_MONITOR, MonitorSettings.DEFAULT
                    .with(Area.WHOLE, image("photo.jpg", Alignment.RIGHT, FillColor.BLACK))
            );

        assertEquals(Optional.of(Path.of("photo.jpg@1920x1080-RIGHT-BLACK")), wallpaper);
        assertEquals(List.of("set left:photo.jpg@1920x1080-RIGHT-BLACK"), events);
    }

    @Test
    @DisplayName("ランダム変更すると、フォルダが登録された全モニターの壁紙が、左から順に、それぞれのフォルダから選んだ画像になる")
    void randomizing_sets_an_image_from_its_own_folder_on_every_monitor_from_left_to_right() {
        var events = new ArrayList<String>();
        var changer = new ComposingWallpaperChanger(
            recordingService(events, RIGHT_MONITOR, LEFT_MONITOR), NAMING_COMPOSER,
            PICK_RANDOM_PNG,
            recordingRepository(
                events,
                Map.of(
                    "left", folderSettings("left-photos", Alignment.LEFT),
                    "right", folderSettings("right-photos", Alignment.RIGHT)
                )
            )
        );

        changer.randomizeAll();

        assertEquals(
            List.of(
                "set left:random.png@1920x1080-LEFT-WHITE",
                "set right:random.png@1080x1920-RIGHT-WHITE"
            ),
            events.stream().filter(event -> event.startsWith("set")).toList()
        );
    }

    @Test
    @DisplayName("フォルダが登録されていないモニターの壁紙は、ランダム変更しても変わらない")
    void randomizing_does_not_change_the_wallpaper_of_a_monitor_without_a_folder() {
        var events = new ArrayList<String>();
        var changer = new ComposingWallpaperChanger(
            recordingService(events, LEFT_MONITOR, RIGHT_MONITOR), NAMING_COMPOSER,
            PICK_RANDOM_PNG,
            recordingRepository(
                events, Map.of("right", folderSettings("right-photos", Alignment.LEFT))
            )
        );

        changer.randomizeAll();

        assertEquals(
            List.of("set right:random.png@1080x1920-LEFT-WHITE"),
            events.stream().filter(event -> event.startsWith("set")).toList()
        );
    }

    @Test
    @DisplayName("ランダム変更は、モニターごとの現在の画像を除いて選ぶ")
    void randomizing_avoids_the_current_image_of_each_monitor() {
        var avoided = new HashMap<Path, Optional<Path>>();
        ImagePicker recordingPicker = (folder, avoid) -> {
            avoided.put(folder, avoid);
            return Optional.of(folder.resolve("random.png"));
        };
        var leftCurrent = Path.of("left-photos", "current.png");
        var changer = new ComposingWallpaperChanger(
            recordingService(new ArrayList<>(), LEFT_MONITOR, RIGHT_MONITOR), NAMING_COMPOSER,
            recordingPicker,
            recordingRepository(
                new ArrayList<>(),
                Map.of(
                    "left", MonitorSettings.DEFAULT.with(
                        Area.WHOLE, new AreaSettings(
                            Optional.of(Path.of("left-photos")), Optional.of(leftCurrent),
                            Alignment.LEFT, FillColor.WHITE
                        )
                    ), "right", folderSettings("right-photos", Alignment.RIGHT)
                )
            )
        );

        changer.randomizeAll();

        assertEquals(
            Map.of(
                Path.of("left-photos"), Optional.of(leftCurrent), Path.of("right-photos"),
                Optional.empty()
            ),
            avoided
        );
    }

    @Test
    @DisplayName("ランダムに選んだ画像は、壁紙を変える前に、元の画像として保存される")
    void the_picked_image_is_saved_as_the_source_image_before_the_wallpaper_changes() {
        var events = new ArrayList<String>();
        var saved = new ArrayList<Map<String, MonitorSettings>>();
        var repository = new NullMonitorSettingsRepository() {
            @Override
            public Map<String, MonitorSettings> load() {
                return Map.of("left", folderSettings("photos", Alignment.LEFT));
            }

            @Override
            public void save(Map<String, MonitorSettings> settings) {
                events.add("save");
                saved.add(settings);
            }
        };
        var changer = new ComposingWallpaperChanger(
            recordingService(events, LEFT_MONITOR), NAMING_COMPOSER, PICK_RANDOM_PNG, repository
        );

        changer.randomizeAll();

        assertEquals(List.of("save", "set left:random.png@1920x1080-LEFT-WHITE"), events);
        assertEquals(
            MonitorSettings.DEFAULT.with(
                Area.WHOLE, new AreaSettings(
                    Optional.of(Path.of("photos")), Optional.of(Path.of("photos", "random.png")),
                    Alignment.LEFT, FillColor.WHITE
                )
            ),
            saved.getLast().get("left")
        );
    }

    @Test
    @DisplayName("ランダム変更の結果として、モニターごとに元の画像を入れた設定と、設定した壁紙が返る")
    void randomizing_returns_the_settings_with_the_source_image_and_the_wallpaper_of_each_monitor() {
        var changer = new ComposingWallpaperChanger(
            recordingService(new ArrayList<>(), LEFT_MONITOR), NAMING_COMPOSER, PICK_RANDOM_PNG,
            recordingRepository(
                new ArrayList<>(), Map.of("left", folderSettings("photos", Alignment.LEFT))
            )
        );

        var changes = changer.randomizeAll();

        assertEquals(
            List.of(
                new WallpaperChange(
                    "left", MonitorSettings.DEFAULT.with(
                        Area.WHOLE, folder("photos")
                            .withImage(Optional.of(Path.of("photos", "random.png")))
                    ), Path.of("random.png@1920x1080-LEFT-WHITE")
                )
            ),
            changes
        );
    }

    @Test
    @DisplayName("どのフォルダからも画像を選べなかったとき、設定は保存されず、壁紙も変わらない")
    void when_no_image_is_picked_nothing_is_saved_and_no_wallpaper_changes() {
        var events = new ArrayList<String>();
        var changer = new ComposingWallpaperChanger(
            recordingService(events, LEFT_MONITOR), NAMING_COMPOSER, (_, _) -> Optional.empty(),
            recordingRepository(events, Map.of("left", folderSettings("empty", Alignment.LEFT)))
        );

        var changes = changer.randomizeAll();

        assertEquals(List.of(), changes);
        assertEquals(List.of(), events);
    }

    @Test
    @DisplayName("分割したモニターでは、左右の画像を並べて合成した壁紙が設定され、その画像が返る")
    void a_split_monitor_gets_a_wallpaper_composed_from_the_left_and_right_images() {
        var events = new ArrayList<String>();
        var changer = new ComposingWallpaperChanger(
            recordingService(events), NAMING_COMPOSER, PICK_RANDOM_PNG,
            new NullMonitorSettingsRepository()
        );
        var settings = MonitorSettings.DEFAULT.withSplit(true)
            .with(Area.LEFT, image("a.png", Alignment.LEFT, FillColor.WHITE))
            .with(Area.RIGHT, image("b.png", Alignment.RIGHT, FillColor.BLACK));

        var wallpaper = changer.change(LEFT_MONITOR, settings);

        var expected = Path.of("a.png@1920x1080-LEFT-WHITE+b.png@1920x1080-RIGHT-BLACK");
        assertEquals(Optional.of(expected), wallpaper);
        assertEquals(List.of("set left:" + expected), events);
    }

    @Test
    @DisplayName("使う範囲のどれにも画像がないとき、壁紙は変わらず、空が返る")
    void the_wallpaper_does_not_change_when_no_active_area_has_an_image() {
        var events = new ArrayList<String>();
        var changer = new ComposingWallpaperChanger(
            recordingService(events), NAMING_COMPOSER, PICK_RANDOM_PNG,
            new NullMonitorSettingsRepository()
        );
        // Only the whole area, which a split monitor does not use, has an image.
        var settings = MonitorSettings.DEFAULT
            .with(Area.WHOLE, image("a.png", Alignment.LEFT, FillColor.WHITE))
            .withSplit(true);

        var wallpaper = changer.change(LEFT_MONITOR, settings);

        assertEquals(Optional.empty(), wallpaper);
        assertEquals(List.of(), events);
    }

    @Test
    @DisplayName("ランダム変更では、分割したモニターの左右それぞれのフォルダから選び、元の画像として返る")
    void randomizing_a_split_monitor_picks_from_the_folders_of_both_halves() {
        var changer = new ComposingWallpaperChanger(
            recordingService(new ArrayList<>(), LEFT_MONITOR), NAMING_COMPOSER, PICK_RANDOM_PNG,
            recordingRepository(
                new ArrayList<>(), Map.of(
                    "left", MonitorSettings.DEFAULT.withSplit(true)
                        .with(Area.LEFT, folder("left-photos"))
                        .with(Area.RIGHT, folder("right-photos"))
                )
            )
        );

        var change = changer.randomizeAll().getFirst();

        assertEquals(
            Optional.of(Path.of("left-photos", "random.png")),
            change.settings().left().image()
        );
        assertEquals(
            Optional.of(Path.of("right-photos", "random.png")),
            change.settings().right().image()
        );
    }

    @Test
    @DisplayName("ランダム変更では、フォルダのない半分の画像は変わらない")
    void randomizing_keeps_the_image_of_a_half_without_a_folder() {
        var events = new ArrayList<String>();
        var changer = new ComposingWallpaperChanger(
            recordingService(events, LEFT_MONITOR), NAMING_COMPOSER, PICK_RANDOM_PNG,
            recordingRepository(
                events, Map.of(
                    "left", MonitorSettings.DEFAULT.withSplit(true)
                        .with(Area.LEFT, folder("photos"))
                        .with(Area.RIGHT, image("fixed.png", Alignment.LEFT, FillColor.WHITE))
                )
            )
        );

        changer.randomizeAll();

        assertEquals(
            List.of(
                "save",
                "set left:random.png@1920x1080-LEFT-WHITE+fixed.png@1920x1080-LEFT-WHITE"
            ),
            events
        );
    }

    private static AreaSettings folder(String folder) {
        return new AreaSettings(
            Optional.of(Path.of(folder)), Optional.empty(), Alignment.LEFT, FillColor.WHITE
        );
    }

    private static AreaSettings image(String image, Alignment alignment, FillColor fillColor) {
        return new AreaSettings(
            Optional.empty(), Optional.of(Path.of(image)), alignment, fillColor
        );
    }

    private static MonitorSettings folderSettings(String folder, Alignment alignment) {
        return MonitorSettings.DEFAULT.with(
            Area.WHOLE, new AreaSettings(
                Optional.of(Path.of(folder)), Optional.empty(), alignment, FillColor.WHITE
            )
        );
    }

    private static WallpaperService recordingService(List<String> events, Monitor... monitors) {
        return new NullWallpaperService() {
            @Override
            public List<Monitor> listMonitors() {
                return List.of(monitors);
            }

            @Override
            public void setWallpaper(String monitorId, Path image) {
                events.add("set " + monitorId + ":" + image);
            }
        };
    }

    private static MonitorSettingsRepository recordingRepository(
        List<String> events, Map<String, MonitorSettings> settings) {
        return new NullMonitorSettingsRepository() {
            @Override
            public Map<String, MonitorSettings> load() {
                return settings;
            }

            @Override
            public void save(Map<String, MonitorSettings> saved) {
                events.add("save");
            }
        };
    }
}
