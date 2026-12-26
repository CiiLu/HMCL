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

import javafx.scene.canvas.Canvas;
import javafx.scene.image.Image;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import org.jackhuang.hmcl.game.TexturesLoader;
import org.jetbrains.annotations.NotNullByDefault;

/// A rounded square that renders the face of a Minecraft player skin.
///
/// The avatar is drawn directly from the supplied skin image, so it can follow
/// an unsaved preview while the skin management dialog is open.
@NotNullByDefault
public final class SkinAvatar extends StackPane {
    /// The square size of an account avatar.
    public static final double ACCOUNT_SIZE = 34;

    /// The square size of a current-skin avatar.
    public static final double CURRENT_SKIN_SIZE = 30;

    /// The rounded corner diameter used by avatar tiles.
    private static final double CORNER_DIAMETER = 12;

    /// The canvas on which the skin face is rendered.
    private final Canvas canvas;

    /// Creates an avatar tile of the given square size.
    ///
    /// @param size the width and height of the tile in JavaFX pixels
    public SkinAvatar(double size) {
        getStyleClass().add("skin-avatar");
        setMinSize(size, size);
        setPrefSize(size, size);
        setMaxSize(size, size);

        canvas = new Canvas(size, size);
        canvas.setMouseTransparent(true);
        getChildren().add(canvas);

        Rectangle clip = new Rectangle(size, size);
        clip.setArcWidth(CORNER_DIAMETER);
        clip.setArcHeight(CORNER_DIAMETER);
        setClip(clip);
    }

    /// Draws the supplied skin texture as the current avatar image.
    ///
    /// @param skin the skin texture whose face and hat layers should be shown
    public void setSkin(Image skin) {
        TexturesLoader.drawAvatar(canvas, skin);
    }
}
