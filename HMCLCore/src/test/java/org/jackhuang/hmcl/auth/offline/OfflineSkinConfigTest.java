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
package org.jackhuang.hmcl.auth.offline;

import com.google.gson.JsonObject;
import org.jackhuang.hmcl.game.skin.SkinModel;
import org.jetbrains.annotations.NotNullByDefault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/// Tests persistence and texture loading for offline skin configurations.
@NotNullByDefault
public final class OfflineSkinConfigTest {
    /// A temporary directory provided by JUnit.
    @TempDir
    Path tempDir;

    /// Verifies that writing and reading storage preserves all fields, including the model.
    @Test
    public void storageRoundTripPreservesTextureModel() {
        OfflineSkinConfig original = new OfflineSkinConfig(
                OfflineSkinConfig.Type.LOCAL_FILE,
                SkinModel.SLIM,
                tempDir.resolve("skin.png").toString(),
                tempDir.resolve("cape.png").toString()
        );
        JsonObject storage = new JsonObject();
        original.writeStorage(storage);

        assertEquals("local_file", storage.get("type").getAsString());
        assertEquals("slim", storage.get("textureModel").getAsString());
        assertEquals(original.localSkinPath(), storage.get("localSkinPath").getAsString());
        assertEquals(original.localCapePath(), storage.get("localCapePath").getAsString());
        assertEquals(original, OfflineSkinConfig.fromStorage(storage));
    }

    /// Verifies that a cape-only configuration loads a cape for the default skin.
    @Test
    @EnabledIf("org.jackhuang.hmcl.JavaFXLauncher#isStarted")
    public void defaultSkinCanUseLocalCape() throws Exception {
        Path cape = writeImage("cape.png", 64, 32);
        OfflineSkinConfig config = new OfflineSkinConfig(
                OfflineSkinConfig.Type.DEFAULT,
                SkinModel.SLIM,
                null,
                cape.toString()
        );

        LoadedOfflineSkin loaded = config.load().run();
        assertNotNull(loaded);
        assertEquals(SkinModel.SLIM, loaded.model());
        assertNull(loaded.skin());
        assertNotNull(loaded.cape());
    }

    /// Verifies that built-in skin types can be combined with a local cape.
    @Test
    @EnabledIf("org.jackhuang.hmcl.JavaFXLauncher#isStarted")
    public void builtInSkinCanUseLocalCape() throws Exception {
        Path cape = writeImage("cape.png", 64, 32);
        OfflineSkinConfig config = new OfflineSkinConfig(
                OfflineSkinConfig.Type.ALEX,
                SkinModel.SLIM,
                null,
                cape.toString()
        );

        LoadedOfflineSkin loaded = config.load().run();
        assertNotNull(loaded);
        assertEquals(SkinModel.SLIM, loaded.model());
        assertNotNull(loaded.skin());
        assertNotNull(loaded.cape());
    }

    /// Verifies that a missing optional cape does not prevent a local skin from loading.
    @Test
    @EnabledIf("org.jackhuang.hmcl.JavaFXLauncher#isStarted")
    public void missingCapeDoesNotBreakLocalSkin() throws Exception {
        Path skin = writeImage("skin.png", 64, 64);
        Path missingCape = tempDir.resolve("missing-cape.png");
        OfflineSkinConfig config = new OfflineSkinConfig(
                OfflineSkinConfig.Type.LOCAL_FILE,
                SkinModel.WIDE,
                skin.toString(),
                missingCape.toString()
        );

        LoadedOfflineSkin loaded = config.load().run();
        assertNotNull(loaded);
        assertNotNull(loaded.skin());
        assertNull(loaded.cape());
        assertEquals(SkinModel.WIDE, loaded.model());
    }

    /// Verifies that a local skin and cape are loaded together.
    @Test
    @EnabledIf("org.jackhuang.hmcl.JavaFXLauncher#isStarted")
    public void localSkinAndCapeLoadTogether() throws Exception {
        Path skin = writeImage("skin.png", 64, 64);
        Path cape = writeImage("cape.png", 64, 32);
        OfflineSkinConfig config = new OfflineSkinConfig(
                OfflineSkinConfig.Type.LOCAL_FILE,
                SkinModel.SLIM,
                skin.toString(),
                cape.toString()
        );

        LoadedOfflineSkin loaded = config.load().run();
        assertNotNull(loaded);
        assertNotNull(loaded.skin());
        assertNotNull(loaded.cape());
        assertEquals(SkinModel.SLIM, loaded.model());
    }

    /// Writes a small annotated PNG fixture.
    ///
    /// @param name   the file name
    /// @param width  the image width
    /// @param height the image height
    /// @return the path of the written file
    /// @throws IOException if the PNG cannot be written
    private Path writeImage(String name, int width, int height) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int alpha = 0xFF000000;
                int red = (x * 3) & 0xFF;
                int green = (y * 5) & 0xFF;
                int blue = ((x + y) * 7) & 0xFF;
                image.setRGB(x, y, alpha | (red << 16) | (green << 8) | blue);
            }
        }
        Path file = tempDir.resolve(name);
        ImageIO.write(image, "png", file.toFile());
        assertTrue(Files.isRegularFile(file));
        return file;
    }
}
