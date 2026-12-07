package com.sosuisha.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MonitorSettingsTest {
    private static final AreaSettings PHOTOS = new AreaSettings(
        Optional.of(Path.of("photos")), Optional.empty(), Alignment.RIGHT, FillColor.BLACK
    );

    @Test
    @DisplayName("分割しない設定では、使う範囲は全体だけである")
    void settings_that_are_not_split_use_only_the_whole_area() {
        var settings = MonitorSettings.DEFAULT.withSplit(false);

        assertEquals(List.of(Area.WHOLE), settings.activeAreas());
    }

    @Test
    @DisplayName("分割した設定では、使う範囲は左と右である")
    void split_settings_use_the_left_and_the_right_areas() {
        var settings = MonitorSettings.DEFAULT.withSplit(true);

        assertEquals(List.of(Area.LEFT, Area.RIGHT), settings.activeAreas());
    }

    @Test
    @DisplayName("1つの範囲の設定を替えても、ほかの範囲の設定は変わらない")
    void replacing_the_settings_of_one_area_keeps_the_other_areas() {
        var settings = MonitorSettings.DEFAULT.with(Area.LEFT, PHOTOS);

        assertEquals(PHOTOS, settings.area(Area.LEFT));
        assertEquals(AreaSettings.DEFAULT, settings.area(Area.WHOLE));
        assertEquals(AreaSettings.DEFAULT, settings.area(Area.RIGHT));
    }
}
