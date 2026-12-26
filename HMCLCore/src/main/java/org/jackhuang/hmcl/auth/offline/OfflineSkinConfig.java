/*
 * Hello Minecraft! Launcher
 * Copyright (C) 2020  huangyuhui <huanghongxun2008@126.com> and contributors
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
import javafx.scene.image.Image;
import org.jackhuang.hmcl.game.skin.SkinModel;
import org.jackhuang.hmcl.task.Task;
import org.jackhuang.hmcl.util.gson.JsonUtils;
import org.jackhuang.hmcl.util.io.FileUtils;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;

import static org.jackhuang.hmcl.util.logging.Logger.LOG;

public record OfflineSkinConfig(Type type, SkinModel textureModel, String localSkinPath, String localCapePath) {

    public enum Type {
        DEFAULT,
        ALEX,
        ARI,
        EFE,
        KAI,
        MAKENA,
        NOOR,
        STEVE,
        SUNNY,
        ZURI,
        LOCAL_FILE;

        public static Type fromStorage(String type) {
            return switch (type) {
                case "default" -> DEFAULT;
                case "alex" -> ALEX;
                case "ari" -> ARI;
                case "efe" -> EFE;
                case "kai" -> KAI;
                case "makena" -> MAKENA;
                case "noor" -> NOOR;
                case "steve" -> STEVE;
                case "sunny" -> SUNNY;
                case "zuri" -> ZURI;
                case "local_file" -> LOCAL_FILE;
                default -> null;
            };
        }
    }

    @Override
    public SkinModel textureModel() {
        return textureModel == null ? SkinModel.WIDE : textureModel;
    }

    public Task<LoadedOfflineSkin> load() {
        switch (type) {
            case DEFAULT:
                return Task.supplyAsync(() -> {
                    HashedTexture cape = loadCapeTexture();
                    return cape == null ? null : new LoadedOfflineSkin(textureModel(), null, cape);
                });
            case ALEX:
            case ARI:
            case EFE:
            case KAI:
            case MAKENA:
            case NOOR:
            case STEVE:
            case SUNNY:
            case ZURI:
                SkinModel model = this.textureModel != null ? this.textureModel : type == Type.ALEX ? SkinModel.SLIM : SkinModel.WIDE;
                String resource = (model == SkinModel.SLIM ? "/assets/img/skin/slim/" : "/assets/img/skin/wide/") + type.name().toLowerCase(Locale.ROOT) + ".png";

                return Task.supplyAsync(() -> new LoadedOfflineSkin(
                        model,
                        HashedTexture.loadTexture(new Image(resource)),
                        loadCapeTexture()
                ));
            case LOCAL_FILE:
                return Task.supplyAsync(() -> {
                    HashedTexture skin = null, cape = null;
                    Optional<Path> skinPath = FileUtils.tryGetPath(localSkinPath);
                    Optional<Path> capePath = FileUtils.tryGetPath(localCapePath);
                    if (skinPath.isPresent()) skin = HashedTexture.loadTexture(Files.newInputStream(skinPath.get()));
                    if (capePath.isPresent() && Files.isRegularFile(capePath.get())) {
                        cape = HashedTexture.loadTexture(Files.newInputStream(capePath.get()));
                    }
                    return new LoadedOfflineSkin(textureModel(), skin, cape);
                });
            default:
                throw new UnsupportedOperationException();
        }
    }

    /// Loads the optional local cape texture.
    ///
    /// Missing or unreadable cape files are ignored so a stale optional cape
    /// cannot prevent the offline skin from loading. Callers that need to
    /// report the failure, such as the skin management dialog, validate the
    /// path themselves before persisting it.
    ///
    /// @return the loaded cape texture, or `null` when none is configured or
    ///         the file cannot be read
    private @Nullable HashedTexture loadCapeTexture() {
        Optional<Path> capePath = FileUtils.tryGetPath(localCapePath);
        if (capePath.isEmpty() || !Files.isRegularFile(capePath.get())) {
            return null;
        }
        try (InputStream input = Files.newInputStream(capePath.get())) {
            return HashedTexture.loadTexture(input);
        } catch (IOException e) {
            LOG.warning("Failed to load offline cape texture: " + capePath.get(), e);
            return null;
        }
    }

    /// Writes this configuration into an account metadata object.
    ///
    /// The texture model is persisted so a slim skin remains slim after the
    /// account is loaded again.
    ///
    /// @param storage the mutable metadata object owned by the caller
    public void writeStorage(JsonObject storage) {
        storage.addProperty("type", type.name().toLowerCase(Locale.ROOT));
        storage.addProperty("textureModel", textureModel().modelName);
        storage.addProperty("localSkinPath", localSkinPath);
        storage.addProperty("localCapePath", localCapePath);
    }

    /// Reads an offline skin configuration from account metadata.
    ///
    /// @param storage the metadata object, possibly `null`
    /// @return the parsed configuration, or `null` when no skin is stored
    public static @Nullable OfflineSkinConfig fromStorage(JsonObject storage) {
        if (storage == null) return null;

        String typeText = JsonUtils.getString(storage, "type");
        Type type = typeText != null ? Type.fromStorage(typeText) : Type.DEFAULT;
        if (type == null) {
            type = Type.DEFAULT;
        }
        String textureModel = JsonUtils.getString(storage, "textureModel", "default");
        String localSkinPath = JsonUtils.getString(storage, "localSkinPath");
        String localCapePath = JsonUtils.getString(storage, "localCapePath");

        return new OfflineSkinConfig(type, "slim".equals(textureModel) ? SkinModel.SLIM : SkinModel.WIDE, localSkinPath, localCapePath);
    }

}
