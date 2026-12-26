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
import org.jackhuang.hmcl.util.skin.NormalizedSkin;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;

/// File loading, validation and formatting helpers shared by skin dialogs.
@NotNullByDefault
public final class SkinImageSupport {
    /// Size of one kilobyte in bytes.
    private static final long KIB = 1024L;

    /// Size of one megabyte in bytes.
    private static final long MIB = KIB * 1024L;

    /// Prevents instantiation of this utility class.
    private SkinImageSupport() {
    }

    /// Returns whether the path has a PNG file name.
    ///
    /// @param path the file path to inspect
    /// @return `true` if the file name ends with `.png`, ignoring case
    public static boolean isPng(Path path) {
        return path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png");
    }

    /// Loads and validates a skin image chosen by the user.
    ///
    /// @param path the PNG file selected by the user
    /// @return the loaded skin image
    /// @throws IOException          if the file cannot be read
    /// @throws InvalidSkinException if the file is not a supported skin image
    public static Image loadSkin(Path path) throws IOException, InvalidSkinException {
        Image image = loadPng(path);
        int width = (int) image.getWidth();
        int height = (int) image.getHeight();
        if (width != 64 || (height != 32 && height != 64)) {
            throw new InvalidSkinException("Unsupported skin size " + width + "x" + height);
        }
        new NormalizedSkin(image);
        return image;
    }

    /// Loads and validates a cape image chosen by the user.
    ///
    /// @param path the PNG file selected by the user
    /// @return the loaded cape image
    /// @throws IOException          if the file cannot be read
    /// @throws InvalidSkinException if the file is not a supported cape image
    public static Image loadCape(Path path) throws IOException, InvalidSkinException {
        Image image = loadPng(path);
        validateMinecraftTexture(image);
        return image;
    }

    /// Loads a PNG image without enforcing any dimension constraints.
    ///
    /// @param path the image file to load
    /// @return the loaded image
    /// @throws IOException if the image cannot be decoded
    private static Image loadPng(Path path) throws IOException {
        try {
            Image image = FXUtils.loadImage(path);
            if (image.isError()) {
                throw new IOException("Failed to decode image", image.getException());
            }
            return image;
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("Failed to load image", e);
        }
    }

    /// Validates that a texture has a Minecraft-compatible layout.
    ///
    /// Minecraft accepts 64×32 and 64×64 textures. The normalization helper
    /// additionally accepts integral HD multiples and performs the same
    /// validation used by the game.
    ///
    /// @param image the image to validate
    /// @throws InvalidSkinException if the image dimensions are not supported
    public static void validateMinecraftTexture(Image image) throws InvalidSkinException {
        new NormalizedSkin(image);
    }

    /// Detects the arm model of a skin texture.
    ///
    /// @param image    the skin texture to inspect
    /// @param fallback the model to use if detection fails
    /// @return the detected model, or `fallback` if detection fails
    public static SkinModel detectSkinModel(Image image, SkinModel fallback) {
        try {
            return new NormalizedSkin(image).isSlim() ? SkinModel.SLIM : SkinModel.WIDE;
        } catch (InvalidSkinException e) {
            return fallback;
        }
    }

    /// Formats texture dimensions together with an optional file size.
    ///
    /// @param image     the texture being described
    /// @param fileBytes the encoded file size, or a negative value to omit it
    /// @return a compact label such as `64×32 · 12 KB`
    public static String describeTexture(Image image, long fileBytes) {
        String dimensions = (int) image.getWidth() + "×" + (int) image.getHeight();
        if (fileBytes < 0) {
            return dimensions;
        }
        return dimensions + " · " + formatFileSize(fileBytes);
    }

    /// Builds a crisp, nearest-neighbor thumbnail of the cape's front face.
    ///
    /// Minecraft cape textures are pixel art; using JavaFX's viewport/scaling
    /// pipeline with smoothing produces a blurry result in the list. This
    /// method crops the standard front panel `(1, 0, 10, 17)` and maps every
    /// destination pixel to one source pixel, preserving hard pixel edges at
    /// any integer output size.
    ///
    /// @param source the full cape texture
    /// @param width  the requested thumbnail width in pixels
    /// @param height the requested thumbnail height in pixels
    /// @return a new image containing only the hard-edged front-panel preview
    public static Image createCapePreview(Image source, int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Preview dimensions must be positive");
        }
        int sourceWidth = (int) source.getWidth();
        int sourceHeight = (int) source.getHeight();
        int cropX = sourceWidth > 1 ? 1 : 0;
        int cropWidth = Math.max(1, Math.min(10, sourceWidth - cropX));
        int cropHeight = Math.max(1, Math.min(17, sourceHeight));

        PixelReader reader = source.getPixelReader();
        if (reader == null) {
            throw new IllegalArgumentException("Cape texture has no readable pixels");
        }
        WritableImage preview = new WritableImage(width, height);
        PixelWriter writer = preview.getPixelWriter();
        for (int y = 0; y < height; y++) {
            int sourceY = Math.min(cropHeight - 1, y * cropHeight / height);
            for (int x = 0; x < width; x++) {
                int sourceX = cropX + Math.min(cropWidth - 1, x * cropWidth / width);
                writer.setArgb(x, y, reader.getArgb(sourceX, sourceY));
            }
        }
        return preview;
    }

    /// Formats a file size in bytes using binary units.
    ///
    /// @param bytes the file size in bytes; negative values are treated as zero
    /// @return a compact file size label
    public static String formatFileSize(long bytes) {
        long safeBytes = Math.max(0, bytes);
        if (safeBytes < KIB) {
            return safeBytes + " B";
        }
        if (safeBytes < MIB) {
            return Math.max(1, Math.round(safeBytes / (double) KIB)) + " KB";
        }
        return String.format(Locale.ROOT, "%.1f MB", safeBytes / (double) MIB);
    }

    /// Returns the file size of a local path, or `-1` if it cannot be read.
    ///
    /// @param path the path to inspect
    /// @return the file size in bytes, or `-1` when unavailable
    public static long fileSize(@Nullable Path path) {
        if (path == null) {
            return -1;
        }
        try {
            return java.nio.file.Files.size(path);
        } catch (IOException | SecurityException e) {
            return -1;
        }
    }
}
