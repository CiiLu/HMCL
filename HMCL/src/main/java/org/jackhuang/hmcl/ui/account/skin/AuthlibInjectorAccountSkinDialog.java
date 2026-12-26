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

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.jackhuang.hmcl.auth.ServerResponseMalformedException;
import org.jackhuang.hmcl.auth.authlibinjector.AuthlibInjectorAccount;
import org.jackhuang.hmcl.auth.yggdrasil.Texture;
import org.jackhuang.hmcl.auth.yggdrasil.YggdrasilService;
import org.jackhuang.hmcl.game.TexturesLoader;
import org.jackhuang.hmcl.game.skin.Skin;
import org.jackhuang.hmcl.game.skin.SkinModel;
import org.jackhuang.hmcl.game.skin.TextureType;
import org.jackhuang.hmcl.task.Schedulers;
import org.jackhuang.hmcl.task.Task;
import org.jackhuang.hmcl.ui.FXUtils;
import org.jackhuang.hmcl.ui.SVG;
import org.jackhuang.hmcl.ui.construct.HintPane;
import org.jackhuang.hmcl.ui.construct.MessageDialogPane;
import org.jackhuang.hmcl.util.StringUtils;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

import java.io.InputStream;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static java.util.Collections.emptyMap;
import static java.util.Collections.unmodifiableSet;
import static org.jackhuang.hmcl.util.i18n.I18n.i18n;
import static org.jackhuang.hmcl.util.logging.Logger.LOG;

/// Skin management dialog for authlib-injector accounts.
///
/// Authlib-injector exposes only the currently equipped cape, without an id or
/// an owned-cape list, and HMCL does not implement the server's optional cape
/// upload endpoint. The dialog therefore shares the complete left-hand skin
/// controls and shows the current cape and upload capability information on
/// the right without presenting actions that cannot be persisted.
@NotNullByDefault
public final class AuthlibInjectorAccountSkinDialog extends SkinDialogBase<AuthlibInjectorAccount> {
    /// Width of the crisp current-cape preview card image.
    private static final int CAPE_PREVIEW_WIDTH = 40;

    /// Height of the crisp current-cape preview card image.
    private static final int CAPE_PREVIEW_HEIGHT = 68;

    /// Creates and starts loading an authlib-injector account skin dialog.
    ///
    /// @param account the authlib-injector account to edit
    public AuthlibInjectorAccountSkinDialog(AuthlibInjectorAccount account) {
        super(account);
        setCurrentSkinSource(i18n("account.skin.source.yggdrasil"));
        loadProfile();
    }

    /// Loads the profile, skin, current cape and upload capabilities.
    private void loadProfile() {
        startLoading();
        Task.supplyAsync(Schedulers.io(), this::loadAuthlibData)
                .whenComplete(Schedulers.javafx(), (data, error) -> {
                    if (error != null) {
                        markLoadFailed(error, this::loadProfile);
                    } else if (data != null) {
                        applyData(data);
                    }
                })
                .start();
    }

    /// Reads the authlib-injector profile and its current textures.
    ///
    /// @return the loaded preview and capability information
    /// @throws Exception if the profile cannot be read
    private AuthlibData loadAuthlibData() throws Exception {
        var profile = account.getYggdrasilService()
                .getCompleteGameProfile(account.getProfileID())
                .orElseThrow(() -> new ServerResponseMalformedException("Player profile is unavailable"));
        Set<TextureType> uploadable = unmodifiableSet(AuthlibInjectorAccount.getUploadableTextures(profile));
        Map<TextureType, Texture> textures = YggdrasilService.getTextures(profile).orElse(emptyMap());

        TexturesLoader.LoadedTexture fallback = TexturesLoader.getDefaultSkin(account.getProfileID());
        Image skinImage = fallback.image();
        SkinModel model = TexturesLoader.getDefaultModel(account.getProfileID());
        Texture skinTexture = textures.get(TextureType.SKIN);
        if (skinTexture != null && StringUtils.isNotBlank(skinTexture.url())) {
            try {
                TexturesLoader.LoadedTexture loaded = TexturesLoader.loadTexture(skinTexture);
                skinImage = loaded.image();
                String modelName = loaded.metadata().get("model");
                if (modelName == null) {
                    model = SkinImageSupport.detectSkinModel(skinImage, SkinModel.WIDE);
                } else {
                    model = SkinModel.SLIM.modelName.equals(modelName) ? SkinModel.SLIM : SkinModel.WIDE;
                }
            } catch (Exception e) {
                LOG.warning("Failed to load authlib-injector skin texture, using fallback", e);
                skinImage = fallback.image();
                model = TexturesLoader.getDefaultModel(account.getProfileID());
            }
        }

        Image capeImage = null;
        Texture capeTexture = textures.get(TextureType.CAPE);
        if (capeTexture != null && StringUtils.isNotBlank(capeTexture.url())) {
            try {
                capeImage = TexturesLoader.loadTexture(capeTexture).image();
            } catch (Exception e) {
                LOG.warning("Failed to load authlib-injector cape texture", e);
            }
        }

        String homePage = Optional.ofNullable(account.getServer().getLinks().get("homepage"))
                .filter(StringUtils::isNotBlank)
                .orElse(account.getServer().getUrl());
        return new AuthlibData(new Skin(model, skinImage, capeImage), uploadable, homePage);
    }

    /// Applies the loaded authlib-injector data and capabilities.
    ///
    /// @param data the loaded profile data
    private void applyData(AuthlibData data) {
        setSkinEditingAllowed(data.uploadable().contains(TextureType.SKIN));
        setInitialSkin(data.skin());
        setRightContent(createCapeContent(data));
        markReady();
    }

    /// Builds the read-only current-cape column and capability hints.
    ///
    /// @param data the loaded profile data
    /// @return the right-column content
    private VBox createCapeContent(AuthlibData data) {
        Label title = new Label(i18n("account.skin.cape.current.title"));
        title.getStyleClass().add("skin-cape-title");
        HBox heading = new HBox(7, SVG.APPAREL.createIcon(18), title);
        heading.getStyleClass().add("skin-cape-heading");
        heading.setAlignment(Pos.CENTER_LEFT);

        Label subtitle = new Label(i18n("account.skin.cape.current.description"));
        subtitle.getStyleClass().add("skin-cape-subtitle");
        subtitle.setWrapText(true);
        subtitle.setMaxWidth(Double.MAX_VALUE);
        VBox.setMargin(subtitle, new Insets(2, 0, 0, 0));

        VBox content = new VBox(0, heading, subtitle);
        content.getStyleClass().add("skin-cape-pane");
        content.setMaxHeight(Double.MAX_VALUE);
        content.setPadding(new Insets(6, 0, 0, 0));

        boolean canSkin = data.uploadable().contains(TextureType.SKIN);
        boolean canCape = data.uploadable().contains(TextureType.CAPE);
        if (!canSkin || !canCape) {
            HintPane hint = new HintPane(MessageDialogPane.MessageType.WARNING);
            if (!canSkin && !canCape) {
                hint.setSegment(i18n("account.skin.yggdrasil.unsupported.skin_and_cape", data.homePage()));
            } else if (!canSkin) {
                hint.setSegment(i18n("account.skin.yggdrasil.unsupported.skin", data.homePage()));
            } else {
                hint.setSegment(i18n("account.skin.yggdrasil.unsupported.cape", data.homePage()));
            }
            hint.setMaxWidth(Double.MAX_VALUE);
            VBox.setMargin(hint, new Insets(8, 0, 0, 0));
            content.getChildren().add(hint);
        }

        HBox capeCard = createCurrentCapeCard(data.skin().cape());
        VBox.setMargin(capeCard, new Insets(10, 0, 0, 0));
        content.getChildren().add(capeCard);

        Label note = new Label(i18n("account.skin.cape.current.readonly"));
        note.getStyleClass().add("skin-cape-note");
        note.setWrapText(true);
        note.setMaxWidth(Double.MAX_VALUE);
        VBox.setMargin(note, new Insets(8, 0, 0, 1));
        content.getChildren().add(note);
        return content;
    }

    /// Creates the read-only card showing the currently equipped cape.
    ///
    /// @param capeImage the current cape image, or `null` when none is equipped
    /// @return the configured card
    private HBox createCurrentCapeCard(@Nullable Image capeImage) {
        StackPane previewBox = new StackPane();
        previewBox.getStyleClass().add("cape-option-icon");
        previewBox.setMinSize(42, 70);
        previewBox.setPrefSize(42, 70);
        previewBox.setMaxSize(42, 70);

        Label name = new Label();
        name.getStyleClass().add("uploaded-cape-name");
        name.setTextOverrun(OverrunStyle.ELLIPSIS);
        name.setMaxWidth(Double.MAX_VALUE);

        Label details = new Label();
        details.getStyleClass().add("uploaded-cape-details");

        if (capeImage == null) {
            previewBox.getChildren().add(SkinIcons.block(30));
            name.setText(i18n("account.skin.cape.current.none"));
            details.setText(i18n("account.skin.cape.current.description"));
        } else {
            ImageView preview = new ImageView(
                    SkinImageSupport.createCapePreview(capeImage, CAPE_PREVIEW_WIDTH, CAPE_PREVIEW_HEIGHT)
            );
            preview.setPreserveRatio(false);
            preview.setSmooth(false);
            preview.setFitWidth(CAPE_PREVIEW_WIDTH);
            preview.setFitHeight(CAPE_PREVIEW_HEIGHT);
            previewBox.getChildren().add(preview);
            name.setText(i18n("account.skin.cape.current.name"));
            details.setText(SkinImageSupport.describeTexture(capeImage, -1));
        }

        VBox labels = new VBox(2, name, details);
        labels.setAlignment(Pos.CENTER_LEFT);
        labels.setMinWidth(0);
        HBox.setHgrow(labels, Priority.ALWAYS);

        HBox card = new HBox(10, previewBox, labels);
        card.getStyleClass().add("uploaded-cape-card");
        card.setAlignment(Pos.CENTER_LEFT);
        card.setMaxWidth(Double.MAX_VALUE);
        card.setPadding(new Insets(7, 10, 7, 10));
        return card;
    }

    /// Saves a changed skin texture to the authentication server.
    @Override
    protected void onConfirm() {
        Skin current = getPreviewSkin();
        Skin original = getOriginalSkin();
        if (original == null || isSaving()) {
            return;
        }
        boolean skinChanged = current.model() != original.model() || current.skin() != original.skin();
        if (!skinChanged) {
            closeDialog();
            return;
        }

        beginSaving();
        Task.runAsync(Schedulers.io(), () -> {
            try (InputStream input = FXUtils.getInputStreamFromImage(current.skin(), "png")) {
                account.uploadSkin(current.model().isSlim(), input);
            }
        }).whenComplete(Schedulers.javafx(), error -> {
            if (error != null) {
                finishSaveFailure(error);
            } else {
                account.clearCache();
                finishSaveSuccess();
            }
        }).start();
    }

    /// Loaded profile, preview, capabilities and safe homepage link.
    ///
    /// @param skin       the initial skin preview
    /// @param uploadable textures the server allows this account to upload
    /// @param homePage   a safe URL for capability hints
    private record AuthlibData(
            Skin skin,
            @Unmodifiable Set<TextureType> uploadable,
            String homePage
    ) {
    }
}
