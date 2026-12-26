/*
 * Hello Minecraft! Launcher
 * Copyright (C) 2026 huangyuhui <huanghongxun2008@126.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package org.jackhuang.hmcl.ui.account.skin;

import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Path;
import javafx.scene.shape.SVGPath;
import javafx.scene.transform.Scale;
import org.jetbrains.annotations.NotNullByDefault;

/// Small vector graphics used by the skin management dialogs.
@NotNullByDefault
public final class SkinIcons {
    /// Prevents instantiation of this icon factory.
    private SkinIcons() {
    }

    /// Creates the "blocked circle" icon used for the no-cape option.
    ///
    /// @param size the outer diameter in JavaFX pixels
    /// @return a stylable vector icon
    public static Node block(double size) {
        double radius = Math.max(2, size / 2 - 1.5);
        Circle circle = new Circle(radius);
        circle.getStyleClass().add("block-icon");

        Line slash = new Line(-radius * 0.62, radius * 0.62, radius * 0.62, -radius * 0.62);
        slash.getStyleClass().add("block-icon");

        Group group = new Group(circle, slash);
        group.setMouseTransparent(true);
        return group;
    }

    /// Creates the illustrated cape-with-upload-arrow graphic for the drop zone.
    ///
    /// @param scale the scale applied to the 84×88 illustration
    /// @return a stylable scaled illustration
    public static StackPane capeUpload(double scale) {
        SVGPath cape = new SVGPath();
        cape.getStyleClass().add("cape-upload-shape");
        cape.setContent(
                "M27 9 Q32 5 42 5 Q52 5 57 9 L72 20 L72 33 L65 33 L65 71 "
                        + "Q65 80 56 80 L28 80 Q19 80 19 71 L19 33 L12 33 L12 20 Z"
        );

        Path collar = new Path();
        collar.getStyleClass().add("cape-upload-collar");
        collar.getElements().setAll(
                new javafx.scene.shape.MoveTo(33, 14),
                new javafx.scene.shape.QuadCurveTo(42, 21, 51, 14)
        );

        SVGPath arrow = new SVGPath();
        arrow.getStyleClass().add("cape-upload-arrow");
        arrow.setContent("M62 80 V58 H51 L67 38 L83 58 H72 V80 Z");

        StackPane illustration = new StackPane(cape, collar, arrow);
        StackPane.setAlignment(arrow, Pos.BOTTOM_RIGHT);

        Group scaled = new Group(illustration);
        scaled.getTransforms().add(new Scale(scale, scale));
        StackPane graphic = new StackPane(scaled);
        graphic.getStyleClass().add("cape-upload-graphic");
        graphic.setMinSize(84 * scale, 88 * scale);
        graphic.setPrefSize(84 * scale, 88 * scale);
        graphic.setMaxSize(84 * scale, 88 * scale);
        graphic.setMouseTransparent(true);
        return graphic;
    }
}
