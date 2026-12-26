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

import javafx.scene.image.Image;
import javafx.scene.image.PixelReader;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import org.jackhuang.hmcl.game.skin.SkinModel;
import org.jackhuang.hmcl.ui.FXUtils;
import org.jackhuang.hmcl.util.skin.InvalidSkinException;
import org.jetbrains.annotations.NotNullByDefault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/// Tests texture validation, model detection and human-readable texture metadata.
@NotNullByDefault
public final class SkinImageSupportTest {
    /// Verifies that the included player textures pass validation and detect their arm model.
    @Test
    @EnabledIf("org.jackhuang.hmcl.JavaFXLauncher#isStarted")
    public void validatesBundledSkins() {
        Image wide = FXUtils.newBuiltinImage("/assets/img/skin/wide/steve.png");
        Image slim = FXUtils.newBuiltinImage("/assets/img/skin/slim/alex.png");
        assertDoesNotThrow(() -> SkinImageSupport.validateMinecraftTexture(wide));
        assertDoesNotThrow(() -> SkinImageSupport.validateMinecraftTexture(slim));
        assertEquals(SkinModel.WIDE, SkinImageSupport.detectSkinModel(wide, SkinModel.SLIM));
        assertEquals(SkinModel.SLIM, SkinImageSupport.detectSkinModel(slim, SkinModel.WIDE));
    }

    /// Verifies that unsupported image layouts are rejected.
    @Test
    @EnabledIf("org.jackhuang.hmcl.JavaFXLauncher#isStarted")
    public void rejectsUnsupportedDimensions() {
        assertThrows(InvalidSkinException.class, () -> SkinImageSupport.validateMinecraftTexture(new WritableImage(32, 32)));
        assertThrows(InvalidSkinException.class, () -> SkinImageSupport.validateMinecraftTexture(new WritableImage(64, 48)));
    }

    /// Verifies that integral HD multiples remain acceptable to the normalizer.
    @Test
    @EnabledIf("org.jackhuang.hmcl.JavaFXLauncher#isStarted")
    public void acceptsIntegralHdTextures() {
        assertDoesNotThrow(() -> SkinImageSupport.validateMinecraftTexture(new WritableImage(128, 128)));
        assertDoesNotThrow(() -> SkinImageSupport.validateMinecraftTexture(new WritableImage(128, 64)));
    }

    /// Verifies size and dimension formatting.
    @Test
    public void formatsTextureMetadata() {
        assertEquals("654 B", SkinImageSupport.formatFileSize(654));
        assertEquals("12 KB", SkinImageSupport.formatFileSize(12 * 1024));
        assertEquals("1.5 MB", SkinImageSupport.formatFileSize(1536 * 1024));
    }

    /// Verifies the combined dimension and file-size label.
    @Test
    @EnabledIf("org.jackhuang.hmcl.JavaFXLauncher#isStarted")
    public void describesTextureMetadata() {
        Image cape = new WritableImage(64, 32);
        assertEquals("64×32 · 12 KB", SkinImageSupport.describeTexture(cape, 12 * 1024));
        assertEquals("64×32", SkinImageSupport.describeTexture(cape, -1));
    }

    /// Verifies that cape thumbnails pick source pixels without interpolation.
    @Test
    @EnabledIf("org.jackhuang.hmcl.JavaFXLauncher#isStarted")
    public void capePreviewUsesHardEdges() {
        WritableImage source = new WritableImage(64, 32);
        PixelWriter sourceWriter = source.getPixelWriter();
        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 64; x++) {
                sourceWriter.setArgb(x, y, 0xFF000000 | (x << 16) | (y << 8) | ((x + y) & 0xFF));
            }
        }

        int width = 25;
        int height = 42;
        Image preview = SkinImageSupport.createCapePreview(source, width, height);
        assertEquals(width, (int) preview.getWidth());
        assertEquals(height, (int) preview.getHeight());

        PixelReader reader = preview.getPixelReader();
        for (int y = 0; y < height; y++) {
            int expectedSourceY = y * 17 / height;
            for (int x = 0; x < width; x++) {
                int expectedSourceX = 1 + x * 10 / width;
                int expected = source.getPixelReader().getArgb(expectedSourceX, expectedSourceY);
                assertEquals(expected, reader.getArgb(x, y),
                        "pixel (" + x + ", " + y + ") must map to a source pixel without blending");
            }
        }
    }
}
