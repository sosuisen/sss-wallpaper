package com.sosuisha.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.sosuisha.domain.exception.ImageComposeException;
import com.sosuisha.domain.model.Alignment;
import com.sosuisha.domain.model.AreaSettings;
import com.sosuisha.domain.model.FillColor;
import com.sosuisha.domain.model.Monitor;

class FitImageComposerTest {
    private static final int RED = Color.RED.getRGB();
    private static final int WHITE = Color.WHITE.getRGB();
    private static final int BLACK = Color.BLACK.getRGB();
    private static final int BLUE = Color.BLUE.getRGB();
    private static final Monitor WIDE_MONITOR = new Monitor("wide", 0, 0, 200, 100);

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("縦長の画像を横長のモニターへ左寄せでFitすると、画像は左端に置かれ、残りは白になる")
    void a_tall_image_fitted_left_on_a_wide_monitor_is_placed_at_the_left_edge_with_white_elsewhere() {
        // The image is twice the monitor height, so it is shrunk to 50x100.
        var fitted =
            FitImageComposer.fit(redImage(100, 200), 200, 100, Alignment.LEFT, FillColor.WHITE);

        assertEquals(RED, fitted.getRGB(0, 50));
        assertEquals(RED, fitted.getRGB(48, 50));
        assertEquals(WHITE, fitted.getRGB(52, 50));
        assertEquals(WHITE, fitted.getRGB(199, 50));
    }

    @Test
    @DisplayName("右寄せでFitすると、画像は右端に置かれ、残りは白になる")
    void an_image_fitted_right_is_placed_at_the_right_edge_with_white_elsewhere() {
        // The image is twice the monitor height, so it is shrunk to 50x100.
        var fitted =
            FitImageComposer.fit(redImage(100, 200), 200, 100, Alignment.RIGHT, FillColor.WHITE);

        assertEquals(WHITE, fitted.getRGB(0, 50));
        assertEquals(WHITE, fitted.getRGB(147, 50));
        assertEquals(RED, fitted.getRGB(151, 50));
        assertEquals(RED, fitted.getRGB(199, 50));
    }

    @Test
    @DisplayName("横長の画像を縦長のモニターへFitすると、縦横比を保ったまま縮小され、上下中央に置かれる")
    void a_wide_image_fitted_on_a_tall_monitor_is_shrunk_keeping_its_aspect_ratio_and_centered_vertically() {
        // The image is twice the monitor width, so it is shrunk to 100x50.
        var fitted =
            FitImageComposer.fit(redImage(200, 100), 100, 200, Alignment.LEFT, FillColor.WHITE);

        assertEquals(WHITE, fitted.getRGB(50, 73));
        assertEquals(RED, fitted.getRGB(50, 77));
        assertEquals(RED, fitted.getRGB(50, 123));
        assertEquals(WHITE, fitted.getRGB(50, 127));
    }

    @Test
    @DisplayName("合成した画像は、モニターと同じ大きさのPNGファイルとして保存される")
    void the_composed_image_is_saved_as_a_png_file_of_the_monitor_size() throws IOException {
        var composer = new FitImageComposer(tempDir.resolve("out"));

        var composed =
            composer.compose(
                WIDE_MONITOR,
                whole(writeRedPng("source.jpg", 50, 100), Alignment.LEFT, FillColor.WHITE)
            );

        var image = ImageIO.read(composed.toFile());
        assertEquals(200, image.getWidth());
        assertEquals(100, image.getHeight());
        assertEquals("png", composed.getFileName().toString().replaceAll(".*\\.", ""));
    }

    @Test
    @DisplayName("同じモニターの古い合成画像は、新しい画像を作るときに削除される")
    void the_old_composed_image_of_the_same_monitor_is_deleted_when_a_new_one_is_made()
        throws IOException {
        var composer = new FitImageComposer(tempDir.resolve("out"));
        var source = writeRedPng("source.png", 50, 100);
        var first = composer.compose(WIDE_MONITOR, whole(source, Alignment.LEFT, FillColor.WHITE));

        var second =
            composer.compose(WIDE_MONITOR, whole(source, Alignment.RIGHT, FillColor.WHITE));

        assertFalse(Files.exists(first));
        try (var files = Files.list(tempDir.resolve("out"))) {
            assertEquals(List.of(second), files.toList());
        }
    }

    @Test
    @DisplayName("ほかのモニターの合成画像は、新しい画像を作るときに削除されない")
    void the_composed_image_of_another_monitor_is_not_deleted_when_a_new_one_is_made()
        throws IOException {
        var composer = new FitImageComposer(tempDir.resolve("out"));
        var source = writeRedPng("source.png", 50, 100);
        var other = composer.compose(
            new Monitor("other", 200, 0, 200, 100), whole(source, Alignment.LEFT, FillColor.WHITE)
        );

        composer.compose(WIDE_MONITOR, whole(source, Alignment.LEFT, FillColor.WHITE));

        assertTrue(Files.exists(other));
    }

    @Test
    @DisplayName("古い合成画像を別のプロセスが開いていて消せないとき、新しい画像を保存し、古い画像は残る")
    void a_new_image_is_saved_and_the_old_one_remains_when_another_process_holds_the_old_one()
        throws IOException {
        var composer = new FitImageComposer(tempDir.resolve("out"));
        var source = writeRedPng("source.png", 50, 100);
        var old = composer.compose(WIDE_MONITOR, whole(source, Alignment.LEFT, FillColor.WHITE));

        try (var _ = holdWithoutDeleteSharing(old)) {
            var composed =
                composer.compose(WIDE_MONITOR, whole(source, Alignment.LEFT, FillColor.WHITE));

            assertTrue(Files.exists(composed));
            assertTrue(Files.exists(old));
        }
    }

    @Test
    @DisplayName("消せない古い合成画像があっても、ほかの古い合成画像は消える")
    void other_old_images_are_deleted_even_when_one_old_image_cannot_be_deleted()
        throws IOException {
        var composer = new FitImageComposer(tempDir.resolve("out"));
        var source = writeRedPng("source.png", 50, 100);
        var held = composer.compose(WIDE_MONITOR, whole(source, Alignment.LEFT, FillColor.WHITE));

        try (var _ = holdWithoutDeleteSharing(held)) {
            var deletable =
                composer.compose(WIDE_MONITOR, whole(source, Alignment.LEFT, FillColor.WHITE));

            composer.compose(WIDE_MONITOR, whole(source, Alignment.LEFT, FillColor.WHITE));

            assertFalse(Files.exists(deletable));
        }
    }

    @Test
    @DisplayName("消せなかった古い合成画像は、解放されたあとの合成で消える")
    void an_old_image_that_could_not_be_deleted_is_deleted_by_a_compose_after_its_release()
        throws IOException {
        var composer = new FitImageComposer(tempDir.resolve("out"));
        var source = writeRedPng("source.png", 50, 100);
        var old = composer.compose(WIDE_MONITOR, whole(source, Alignment.LEFT, FillColor.WHITE));
        try (var _ = holdWithoutDeleteSharing(old)) {
            composer.compose(WIDE_MONITOR, whole(source, Alignment.LEFT, FillColor.WHITE));
        }

        composer.compose(WIDE_MONITOR, whole(source, Alignment.LEFT, FillColor.WHITE));

        assertFalse(Files.exists(old));
    }

    @Test
    @DisplayName("画像として読めないファイルを合成しようとすると、ImageComposeExceptionを投げる")
    void composing_a_file_that_is_not_an_image_throws_image_compose_exception() throws IOException {
        var composer = new FitImageComposer(tempDir.resolve("out"));
        var notImage = Files.writeString(tempDir.resolve("broken.png"), "not an image");

        assertThrows(
            ImageComposeException.class,
            () -> composer.compose(WIDE_MONITOR, whole(notImage, Alignment.LEFT, FillColor.WHITE))
        );
    }

    @Test
    @DisplayName("黒で埋めるようにFitすると、画像以外は黒になる")
    void an_image_fitted_with_black_fill_is_black_outside_the_image() {
        var fitted =
            FitImageComposer.fit(redImage(50, 100), 200, 100, Alignment.LEFT, FillColor.BLACK);

        assertEquals(RED, fitted.getRGB(0, 50));
        assertEquals(BLACK, fitted.getRGB(52, 50));
        assertEquals(BLACK, fitted.getRGB(199, 50));
    }

    @Test
    @DisplayName("元の画像が消されているとき、合成しようとするとImageComposeExceptionを投げる")
    void composing_a_deleted_source_image_throws_image_compose_exception() {
        var composer = new FitImageComposer(tempDir.resolve("out"));
        var deleted = tempDir.resolve("deleted.png");

        assertThrows(
            ImageComposeException.class,
            () -> composer.compose(WIDE_MONITOR, whole(deleted, Alignment.LEFT, FillColor.WHITE))
        );
    }

    @Test
    @DisplayName("合成した画像を保存できないとき、ImageComposeExceptionを投げる")
    void a_composed_image_that_cannot_be_saved_throws_image_compose_exception() throws IOException {
        // A file in place of the output folder makes saving fail.
        var notFolder = Files.createFile(tempDir.resolve("out"));
        var composer = new FitImageComposer(notFolder);
        var source = writeRedPng("source.png", 50, 100);

        assertThrows(
            ImageComposeException.class,
            () -> composer.compose(WIDE_MONITOR, whole(source, Alignment.LEFT, FillColor.WHITE))
        );
    }

    @Test
    @DisplayName("範囲が2つのとき、左の画像は左半分に、右の画像は右半分に、それぞれの寄せ方と埋める色で収まる")
    void with_two_areas_each_image_is_fitted_in_its_half_with_its_own_alignment_and_fill_color()
        throws IOException {
        var composer = new FitImageComposer(tempDir.resolve("out"));
        // Each image is twice the height of a 100x100 half, so it is shrunk to 50x100.
        var left = new AreaSettings(
            Optional.empty(), Optional.of(writePng("left.png", Color.RED, 100, 200)),
            Alignment.LEFT, FillColor.WHITE
        );
        var right = new AreaSettings(
            Optional.empty(), Optional.of(writePng("right.png", Color.BLUE, 100, 200)),
            Alignment.RIGHT, FillColor.BLACK
        );

        var image =
            ImageIO.read(composer.compose(WIDE_MONITOR, List.of(left, right)).toFile());

        assertEquals(RED, image.getRGB(0, 50));
        assertEquals(WHITE, image.getRGB(52, 50));
        assertEquals(WHITE, image.getRGB(98, 50));
        assertEquals(BLACK, image.getRGB(102, 50));
        assertEquals(BLACK, image.getRGB(147, 50));
        assertEquals(BLUE, image.getRGB(151, 50));
        assertEquals(BLUE, image.getRGB(199, 50));
    }

    @Test
    @DisplayName("画像のない範囲は、その範囲の埋める色で埋まる")
    void an_area_without_an_image_is_filled_with_its_fill_color() throws IOException {
        var composer = new FitImageComposer(tempDir.resolve("out"));
        // White, because a canvas that nothing is drawn on is black.
        var empty =
            new AreaSettings(Optional.empty(), Optional.empty(), Alignment.LEFT, FillColor.WHITE);
        var right = new AreaSettings(
            Optional.empty(), Optional.of(writePng("right.png", Color.RED, 100, 100)),
            Alignment.LEFT, FillColor.BLACK
        );

        var image =
            ImageIO.read(composer.compose(WIDE_MONITOR, List.of(empty, right)).toFile());

        assertEquals(WHITE, image.getRGB(0, 50));
        assertEquals(WHITE, image.getRGB(99, 50));
        assertEquals(RED, image.getRGB(100, 50));
    }

    private static List<AreaSettings> whole(
        Path source, Alignment alignment, FillColor fillColor) {
        return List
            .of(new AreaSettings(Optional.empty(), Optional.of(source), alignment, fillColor));
    }

    /**
     * Opens a file as another process would. On Windows, FileInputStream does
     * not share delete access, so the file cannot be deleted while it is open.
     */
    private static FileInputStream holdWithoutDeleteSharing(Path file) throws IOException {
        return new FileInputStream(file.toFile());
    }

    private static BufferedImage redImage(int width, int height) {
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        graphics.setColor(Color.RED);
        graphics.fillRect(0, 0, width, height);
        graphics.dispose();
        return image;
    }

    private Path writeRedPng(String name, int width, int height) throws IOException {
        return writePng(name, Color.RED, width, height);
    }

    private Path writePng(String name, Color color, int width, int height) throws IOException {
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        graphics.setColor(color);
        graphics.fillRect(0, 0, width, height);
        graphics.dispose();
        var file = tempDir.resolve(name);
        // The content is PNG even for a .jpg name. ImageIO reads by content.
        ImageIO.write(image, "png", file.toFile());
        return file;
    }
}
