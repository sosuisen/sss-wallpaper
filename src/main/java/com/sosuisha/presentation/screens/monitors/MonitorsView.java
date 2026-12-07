package com.sosuisha.presentation.screens.monitors;

import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;

import com.sosuisha.domain.model.Alignment;
import com.sosuisha.domain.model.Area;
import com.sosuisha.domain.model.FillColor;
import com.sosuisha.domain.model.Monitor;
import com.sosuisha.presentation.FileDrop;
import com.sosuisha.presentation.View;

import atlantafx.base.theme.Styles;

import io.github.sosuisen.jfxbuilder.controls.ButtonBuilder;
import io.github.sosuisen.jfxbuilder.controls.CheckBoxBuilder;
import io.github.sosuisen.jfxbuilder.controls.ComboBoxBuilder;
import io.github.sosuisen.jfxbuilder.controls.LabelBuilder;
import io.github.sosuisen.jfxbuilder.graphics.HBoxBuilder;
import io.github.sosuisen.jfxbuilder.graphics.HeaderBarBuilder;
import io.github.sosuisen.jfxbuilder.graphics.ImageViewBuilder;
import io.github.sosuisen.jfxbuilder.graphics.SceneBuilder;
import io.github.sosuisen.jfxbuilder.graphics.StackPaneBuilder;
import io.github.sosuisen.jfxbuilder.graphics.VBoxBuilder;
import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.Region;

/**
 * View that shows the frames of all monitors.
 */
public class MonitorsView implements View {
    private static final String TITLE = "SSS Wallpaper";
    private static final double WIDTH = 1000;
    private static final double HEIGHT = 400;
    private static final String LABEL_STYLE =
        "-fx-background-color: rgba(255, 255, 255, 0.75); -fx-padding: 2 6;";

    private final MonitorsViewModel viewModel;
    private final Scene scene;

    /**
     * Creates the view.
     *
     * @param viewModel view model of the monitors screen
     * @throws NullPointerException if viewModel is null
     */
    public MonitorsView(MonitorsViewModel viewModel) {
        this.viewModel = Objects.requireNonNull(viewModel, "viewModel must not be null");
        this.scene = buildSceneGraph();
    }

    @Override
    public Scene getScene() {
        return scene;
    }

    @Override
    public String getTitle() {
        return TITLE;
    }

    private Scene buildSceneGraph() {
        var frames = HBoxBuilder.create()
            .id("monitorFrames")
            .spacing(10)
            .build();
        viewModel.getMonitors().subscribe(() -> showFrames(frames));
        var randomize = ButtonBuilder.create()
            .id("randomize")
            .text("Randomize all")
            .addStyleClass(Styles.ACCENT)
            .onAction(_ -> viewModel.randomizeAll())
            .build();
        var content = VBoxBuilder.withChildren(randomize, frames)
            .alignment(Pos.TOP_CENTER)
            .spacing(10)
            .padding(new Insets(10))
            .build();
        return SceneBuilder
            .create(VBoxBuilder.withChildren(headerBar(), content).build(), WIDTH, HEIGHT)
            .build();
    }

    private static HeaderBar headerBar() {
        return HeaderBarBuilder.create()
            .id("headerBar")
            .left(
                LabelBuilder.create()
                    .id("title")
                    .text(TITLE)
                    .padding(new Insets(0, 10, 0, 10))
                    .build()
            )
            .build();
    }

    private void showFrames(HBox frames) {
        var monitors = viewModel.getMonitors();
        frames.getChildren().setAll(
            IntStream.range(0, monitors.size())
                .mapToObj(i -> column(monitors.get(i), i + 1))
                .toList()
        );
    }

    private Node column(Monitor monitor, int number) {
        return VBoxBuilder.withChildren(
            frame(monitor, number),
            CheckBoxBuilder.create()
                .id("split")
                .text("Split")
                .selectedPropertyApply(
                    selected -> selected.bindBidirectional(viewModel.splitProperty(monitor))
                )
                .build()
        )
            .alignment(Pos.TOP_CENTER)
            .spacing(4)
            .userData(monitor)
            .build();
    }

    private Node frame(Monitor monitor, int number) {
        var size = viewModel.frameSize(monitor);
        var areas = HBoxBuilder.create().build();
        viewModel.activeAreasProperty(monitor)
            .subscribe(active -> showAreas(areas, monitor, size, active));
        return StackPaneBuilder.withChildren(
            ImageViewBuilder.create()
                .id("thumbnail")
                .fitWidth(size.width())
                .fitHeight(size.height())
                .preserveRatio(true)
                .apply(thumbnail -> showWallpaper(thumbnail, monitor, size))
                .build(),
            areas,
            LabelBuilder.create()
                .id("number")
                .text(String.valueOf(number))
                .style(LABEL_STYLE)
                // The number sits on the areas, so it must not catch the dropped files.
                .mouseTransparent(true)
                .build()
        )
            .id("frame")
            .prefWidth(size.width())
            .prefHeight(size.height())
            // The frame keeps the shape of the monitor, so the HBox must not stretch it.
            .apply(frame -> frame.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE))
            .style("-fx-border-color: -color-border-default; -fx-border-width: 2;")
            .build();
    }

    private void showAreas(HBox areas, Monitor monitor, FrameSize size, List<Area> active) {
        double width = size.width() / active.size();
        areas.getChildren().setAll(
            active.stream().map(area -> area(monitor, area, width, size.height())).toList()
        );
    }

    private Node area(Monitor monitor, Area area, double width, double height) {
        return StackPaneBuilder.withChildren(
            LabelBuilder.create()
                .id("sourceName")
                .style(LABEL_STYLE)
                .textPropertyApply(text -> text.bind(viewModel.sourceNameProperty(monitor, area)))
                .alignmentInStackPane(Pos.TOP_CENTER)
                .build(),
            // Stacked, because a frame of a portrait monitor is too narrow
            // for two combo boxes side by side.
            VBoxBuilder.withChildren(
                ButtonBuilder.create()
                    .id("openLocation")
                    .addStyleClass(Styles.SMALL)
                    .text("Open location")
                    .disablePropertyApply(
                        disable -> disable
                            .bind(Bindings.not(viewModel.canOpenLocationProperty(monitor, area)))
                    )
                    .onAction(_ -> viewModel.openLocation(monitor, area))
                    .build(),
                ComboBoxBuilder.<Alignment>create()
                    .id("alignment")
                    .addStyleClass(Styles.SMALL)
                    .apply(comboBox -> comboBox.getItems().addAll(Alignment.values()))
                    .valuePropertyApply(
                        prop -> prop.bindBidirectional(viewModel.alignmentProperty(monitor, area))
                    )
                    .build(),
                ComboBoxBuilder.<FillColor>create()
                    .id("fillColor")
                    .addStyleClass(Styles.SMALL)
                    .apply(comboBox -> comboBox.getItems().addAll(FillColor.values()))
                    .valuePropertyApply(
                        prop -> prop.bindBidirectional(viewModel.fillColorProperty(monitor, area))
                    )
                    .build()
            )
                .alignment(Pos.BOTTOM_CENTER)
                .spacing(4)
                .padding(new Insets(4))
                // Without it, the box covers the whole area and the thumbnail.
                .apply(box -> box.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE))
                .alignmentInStackPane(Pos.BOTTOM_CENTER)
                .build()
        )
            .id("area")
            .userData(area)
            .prefWidth(width)
            .prefHeight(height)
            .apply(
                pane -> FileDrop.install(pane, files -> viewModel.dropFiles(monitor, area, files))
            )
            .build();
    }

    private void showWallpaper(ImageView thumbnail, Monitor monitor, FrameSize size) {
        viewModel.wallpaperProperty(monitor).subscribe(
            wallpaper -> thumbnail.setImage(
                wallpaper
                    // Loaded in the background at the frame size, because a
                    // wallpaper of a 4K monitor is large.
                    .map(
                        path -> new Image(
                            path.toUri().toString(), size.width(), size.height(), true, true, true
                        )
                    )
                    .orElse(null)
            )
        );
    }
}
