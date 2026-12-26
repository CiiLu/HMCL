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

import com.jfoenix.controls.JFXSpinner;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.jackhuang.hmcl.auth.ServerResponseMalformedException;
import org.jackhuang.hmcl.auth.microsoft.MicrosoftAccount;
import org.jackhuang.hmcl.auth.microsoft.MicrosoftService;
import org.jackhuang.hmcl.auth.yggdrasil.Texture;
import org.jackhuang.hmcl.game.TexturesLoader;
import org.jackhuang.hmcl.game.skin.Skin;
import org.jackhuang.hmcl.game.skin.SkinModel;
import org.jackhuang.hmcl.task.Schedulers;
import org.jackhuang.hmcl.task.Task;
import org.jackhuang.hmcl.ui.FXUtils;
import org.jackhuang.hmcl.ui.SVG;
import org.jackhuang.hmcl.util.StringUtils;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static java.util.Collections.unmodifiableList;
import static org.jackhuang.hmcl.util.i18n.I18n.i18n;
import static org.jackhuang.hmcl.util.logging.Logger.LOG;

/// Skin management dialog for Microsoft accounts.
///
/// The right column lists every cape returned by the Minecraft profile API,
/// including a localized "no cape" choice, and keeps the selected cape in sync
/// with the 3D preview. Skin and cape changes are uploaded only when confirm is
/// pressed, and only the textures that actually changed are submitted.
@NotNullByDefault
public final class MicrosoftAccountSkinDialog extends SkinDialogBase<MicrosoftAccount> {
    /// Height of one cape option row in JavaFX pixels.
    private static final double CAPE_ROW_HEIGHT = 52;

    /// Width of the hard-edged cape thumbnails rendered in the list.
    private static final int CAPE_PREVIEW_WIDTH = 25;

    /// Height of the hard-edged cape thumbnails rendered in the list.
    private static final int CAPE_PREVIEW_HEIGHT = 42;

    /// Row nodes keyed by their cape option.
    private final Map<CapeOption, HBox> capeRows = new LinkedHashMap<>();

    /// The cape option currently selected in the list.
    private @Nullable CapeOption selectedCape;

    /// The cape id active on the server when the dialog opened, or `null` for none.
    private @Nullable String originalCapeId;

    /// Creates and starts loading a Microsoft account skin dialog.
    ///
    /// @param account the Microsoft account to edit
    public MicrosoftAccountSkinDialog(MicrosoftAccount account) {
        super(account);
        setCurrentSkinSource(i18n("account.skin.source.microsoft"));
        loadProfile();
    }

    /// Fetches the complete profile, skin and cape list in the background.
    private void loadProfile() {
        startLoading();
        Task.supplyAsync(Schedulers.io(), this::loadProfileData)
                .whenComplete(Schedulers.javafx(), (data, error) -> {
                    if (error != null) {
                        markLoadFailed(error, this::loadProfile);
                    } else if (data != null) {
                        applyProfile(data);
                    }
                })
                .start();
    }

    /// Reads the player skin and all owned capes from the Microsoft profile.
    ///
    /// @return the initial preview skin and cape records
    /// @throws Exception if the profile or skin cannot be read
    private ProfileData loadProfileData() throws Exception {
        var response = account.getMinecraftProfileResponse()
                .orElseThrow(() -> new ServerResponseMalformedException("Minecraft profile is unavailable"));

        var skins = response.getSkins();
        MicrosoftService.MinecraftProfileResponseSkin activeSkin = null;
        if (skins != null) {
            for (MicrosoftService.MinecraftProfileResponseSkin skin : skins) {
                if (skin == null || StringUtils.isBlank(skin.url)) {
                    continue;
                }
                if (activeSkin == null) {
                    activeSkin = skin;
                }
                if ("ACTIVE".equalsIgnoreCase(trimToEmpty(skin.state))) {
                    activeSkin = skin;
                    break;
                }
            }
        }

        Image skinImage;
        SkinModel skinModel;
        if (activeSkin != null) {
            try {
                skinImage = TexturesLoader.loadTexture(
                        new Texture(activeSkin.url, null)
                ).image();
                String variant = trimToEmpty(activeSkin.variant);
                if (variant.isEmpty()) {
                    skinModel = SkinImageSupport.detectSkinModel(skinImage, SkinModel.WIDE);
                } else {
                    skinModel = "SLIM".equalsIgnoreCase(variant) ? SkinModel.SLIM : SkinModel.WIDE;
                }
            } catch (Exception e) {
                LOG.warning("Failed to load Microsoft skin texture, using fallback", e);
                TexturesLoader.LoadedTexture fallback = TexturesLoader.getDefaultSkin(account.getProfileID());
                skinImage = fallback.image();
                skinModel = SkinModel.SLIM.modelName.equals(fallback.metadata().get("model"))
                        ? SkinModel.SLIM
                        : SkinModel.WIDE;
            }
        } else {
            TexturesLoader.LoadedTexture fallback = TexturesLoader.getDefaultSkin(account.getProfileID());
            skinImage = fallback.image();
            skinModel = SkinModel.SLIM.modelName.equals(fallback.metadata().get("model"))
                    ? SkinModel.SLIM
                    : SkinModel.WIDE;
        }

        List<MicrosoftService.MinecraftProfileResponseCape> capes = response.getCapes();
        return new ProfileData(
                new Skin(skinModel, skinImage, null),
                capes == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(capes))
        );
    }

    /// Applies the loaded profile data to the preview and the cape list.
    ///
    /// @param data the profile data returned by the background loader
    private void applyProfile(ProfileData data) {
        List<CapeOption> options = buildOptions(data.capes());
        capeRows.clear();

        CapeOption noneOption = options.get(0);
        String activeId = findActiveCapeId(data.capes());
        CapeOption initial = noneOption;
        if (activeId != null) {
            for (CapeOption option : options) {
                if (option.id != null && activeId.equalsIgnoreCase(option.id)) {
                    initial = option;
                    break;
                }
            }
        }
        originalCapeId = initial.none ? null : initial.id;
        selectedCape = initial;

        Image initialCape = initial == noneOption ? null : initial.image.get();
        setInitialSkin(new Skin(data.skin().model(), data.skin().skin(), initialCape));
        setRightContent(createCapeListContent(options));

        // A remote cape image may finish after the dialog has already become ready.
        for (CapeOption option : options) {
            option.image.addListener((observable, oldImage, newImage) -> {
                if (option == selectedCape) {
                    updatePreviewCape(newImage);
                }
            });
        }

        refreshCapeSelection();
        markReady();
    }

    /// Builds the immutable list of cape options, beginning with "none".
    ///
    /// @param capes capes returned by the Minecraft profile API
    /// @return options in display order
    private @Unmodifiable List<CapeOption> buildOptions(List<MicrosoftService.MinecraftProfileResponseCape> capes) {
        List<CapeOption> result = new ArrayList<>();
        CapeOption none = CapeOption.none(
                i18n("account.skin.cape.none"),
                i18n("account.skin.cape.none.description")
        );
        result.add(none);

        Set<String> seenIds = new HashSet<>();
        for (MicrosoftService.MinecraftProfileResponseCape cape : capes) {
            if (cape == null || StringUtils.isBlank(cape.id())) {
                continue;
            }
            String id = cape.id().strip();
            if (!seenIds.add(id.toLowerCase(java.util.Locale.ROOT))) {
                continue;
            }
            CapeCatalog.CapeInfo info = CapeCatalog.resolve(cape.alias());
            CapeOption option = new CapeOption(
                    id,
                    StringUtils.isBlank(cape.url()) ? null : cape.url(),
                    info.resourcePath(),
                    info.name(),
                    info.description()
            );
            result.add(option);
            loadCapeImage(option);
        }
        return unmodifiableList(result);
    }

    /// Finds the id of the currently active cape.
    ///
    /// @param capes capes returned by the profile API
    /// @return the active cape id, or `null` when no valid active cape exists
    private static @Nullable String findActiveCapeId(List<MicrosoftService.MinecraftProfileResponseCape> capes) {
        for (MicrosoftService.MinecraftProfileResponseCape cape : capes) {
            if (cape != null
                    && "ACTIVE".equalsIgnoreCase(trimToEmpty(cape.state()))
                    && StringUtils.isNotBlank(cape.id())) {
                return cape.id().strip();
            }
        }
        return null;
    }

    /// Returns the trimmed text, or an empty string when the value is `null`.
    ///
    /// @param value the value to normalize
    /// @return a non-null trimmed string
    private static String trimToEmpty(@Nullable String value) {
        return value == null ? "" : value.strip();
    }

    /// Starts loading the preview image for a cape option.
    ///
    /// Bundled textures are applied immediately as a responsive placeholder.
    /// When the profile URL is available it is fetched through the shared
    /// texture cache and replaces the placeholder, since a few bundled
    /// previews may be older than the texture currently served by Mojang.
    ///
    /// @param option the option whose preview should be loaded
    private void loadCapeImage(CapeOption option) {
        if (option.none) {
            return;
        }
        boolean hasBundled = option.resourcePath != null;
        if (hasBundled) {
            option.image.set(FXUtils.newBuiltinImage(option.resourcePath));
            option.imageLoading.set(false);
        }
        if (option.url == null) {
            if (!hasBundled) {
                option.imageLoading.set(false);
            }
            return;
        }
        if (!hasBundled) {
            option.imageLoading.set(true);
        }
        Task.supplyAsync(Schedulers.io(), () -> TexturesLoader.loadTexture(new Texture(option.url, null)).image())
                .whenComplete(Schedulers.javafx(), (image, error) -> {
                    option.imageLoading.set(false);
                    if (error != null) {
                        if (!hasBundled) {
                            LOG.warning("Failed to load cape preview image: " + option.url, error);
                        }
                    } else if (image != null) {
                        option.image.set(image);
                    }
                })
                .start();
    }

    /// Builds the heading, subtitle and scrollable cape selector.
    ///
    /// @param options the cape options to show
    /// @return the right-column content
    private VBox createCapeListContent(List<CapeOption> options) {
        Label title = new Label(i18n("account.skin.cape.title"));
        title.getStyleClass().add("skin-cape-title");

        HBox heading = new HBox(7, SVG.APPAREL.createIcon(18), title);
        heading.getStyleClass().add("skin-cape-heading");
        heading.setAlignment(Pos.CENTER_LEFT);

        Label subtitle = new Label(i18n("account.skin.cape.select.description"));
        subtitle.getStyleClass().add("skin-cape-subtitle");
        subtitle.setWrapText(false);
        subtitle.setTextOverrun(OverrunStyle.ELLIPSIS);
        subtitle.setMaxWidth(Double.MAX_VALUE);
        VBox.setMargin(subtitle, new Insets(2, 0, 0, 0));

        VBox list = new VBox(6);
        list.getStyleClass().add("cape-list");
        list.setFillWidth(true);
        list.setPadding(new Insets(0, 6, 0, 0));

        for (CapeOption option : options) {
            HBox row = createCapeRow(option);
            capeRows.put(option, row);
            list.getChildren().add(row);
        }

        if (options.size() == 1) {
            Label empty = new Label(i18n("account.skin.cape.empty"));
            empty.getStyleClass().add("cape-empty-hint");
            empty.setWrapText(true);
            empty.setMaxWidth(Double.MAX_VALUE);
            VBox.setMargin(empty, new Insets(4, 0, 0, 2));
            list.getChildren().add(empty);
        }

        ScrollPane scroll = new ScrollPane(list);
        scroll.getStyleClass().add("cape-scroll-pane");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.setPannable(true);
        scroll.setMinHeight(0);
        scroll.setPrefViewportHeight(300);
        FXUtils.smoothScrolling(scroll);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        VBox.setMargin(scroll, new Insets(8, 0, 0, 0));

        VBox content = new VBox(0, heading, subtitle, scroll);
        content.getStyleClass().add("skin-cape-pane");
        content.setMaxHeight(Double.MAX_VALUE);
        content.setPadding(new Insets(6, 0, 0, 0));
        return content;
    }

    /// Builds one accessible radio-style cape row.
    ///
    /// @param option the cape represented by the row
    /// @return a focusable HBox that selects the option on click or Space/Enter
    private HBox createCapeRow(CapeOption option) {
        HBox row = new HBox(10);
        row.getStyleClass().add("cape-option");
        row.setAlignment(Pos.CENTER_LEFT);
        row.setMinHeight(CAPE_ROW_HEIGHT);
        row.setPrefHeight(CAPE_ROW_HEIGHT);
        row.setMaxHeight(CAPE_ROW_HEIGHT);
        row.setMaxWidth(Double.MAX_VALUE);
        row.setPadding(new Insets(3, 10, 3, 8));
        row.setFocusTraversable(true);
        row.setAccessibleRole(AccessibleRole.RADIO_BUTTON);
        row.setAccessibleText(option.title + " " + option.subtitle);
        row.setUserData(option);

        StackPane icon = createCapeIcon(option);
        HBox.setMargin(icon, new Insets(0, 0, 0, 0));

        Label title = new Label(option.title);
        title.getStyleClass().add("cape-option-title");
        title.setTextOverrun(OverrunStyle.ELLIPSIS);
        title.setMaxWidth(Double.MAX_VALUE);

        Label subtitle = new Label(option.subtitle);
        subtitle.getStyleClass().add("cape-option-subtitle");
        subtitle.setTextOverrun(OverrunStyle.ELLIPSIS);
        subtitle.setMaxWidth(Double.MAX_VALUE);

        VBox labels = new VBox(1, title, subtitle);
        labels.setAlignment(Pos.CENTER_LEFT);
        labels.setMinWidth(0);
        HBox.setHgrow(labels, Priority.ALWAYS);

        Region dot = new Region();
        dot.getStyleClass().add("cape-option-radio-dot");
        StackPane radio = new StackPane(dot);
        radio.getStyleClass().add("cape-option-radio");
        radio.setMouseTransparent(true);

        row.getChildren().addAll(icon, labels, radio);

        row.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                row.requestFocus();
                selectCape(option);
                event.consume();
            }
        });
        row.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.SPACE || event.getCode() == KeyCode.ENTER) {
                selectCape(option);
                event.consume();
            }
        });
        return row;
    }

    /// Creates the preview icon for a row, including loading and fallback states.
    ///
    /// @param option the cape represented by the icon
    /// @return the icon container
    private StackPane createCapeIcon(CapeOption option) {
        StackPane icon = new StackPane();
        icon.getStyleClass().add("cape-option-icon");
        icon.setMinSize(42, 42);
        icon.setPrefSize(42, 42);
        icon.setMaxSize(42, 42);
        icon.setMouseTransparent(true);

        if (option.none) {
            icon.getChildren().add(SkinIcons.block(36));
            return icon;
        }

        ImageView preview = new ImageView();
        preview.setPreserveRatio(false);
        preview.setSmooth(false);
        preview.setFitWidth(CAPE_PREVIEW_WIDTH);
        preview.setFitHeight(CAPE_PREVIEW_HEIGHT);
        preview.imageProperty().bind(Bindings.createObjectBinding(() -> {
            Image image = option.image.get();
            return image == null ? null : SkinImageSupport.createCapePreview(
                    image, CAPE_PREVIEW_WIDTH, CAPE_PREVIEW_HEIGHT);
        }, option.image));
        preview.visibleProperty().bind(option.image.isNotNull());

        SVG fallback = SVG.CROP_9_16;
        javafx.scene.Node fallbackNode = fallback.createIcon(30);
        fallbackNode.getStyleClass().add("cape-option-fallback");
        BooleanBinding noImage = Bindings.isNull(option.image);
        fallbackNode.visibleProperty().bind(noImage.and(option.imageLoading.not()));

        JFXSpinner spinner = new JFXSpinner();
        spinner.getStyleClass().add("cape-option-spinner");
        spinner.setMinSize(20, 20);
        spinner.setPrefSize(20, 20);
        spinner.setMaxSize(20, 20);
        spinner.visibleProperty().bind(option.imageLoading);

        icon.getChildren().addAll(preview, fallbackNode, spinner);
        return icon;
    }

    /// Selects a cape option and synchronizes the preview and row styles.
    ///
    /// @param option the option selected by the user
    private void selectCape(CapeOption option) {
        if (isSaving()) {
            return;
        }
        if (selectedCape != option) {
            selectedCape = option;
            refreshCapeSelection();
            updatePreviewCape(option.none ? null : option.image.get());
        } else {
            refreshCapeSelection();
        }
    }

    /// Updates the selected style of every cape row.
    private void refreshCapeSelection() {
        for (Map.Entry<CapeOption, HBox> entry : capeRows.entrySet()) {
            boolean selected = entry.getKey() == selectedCape;
            entry.getValue().getStyleClass().remove("selected");
            if (selected) {
                entry.getValue().getStyleClass().add("selected");
                entry.getValue().setAccessibleHelp(i18n("account.skin.cape.selected"));
            } else {
                entry.getValue().setAccessibleHelp(null);
            }
        }
    }

    /// Saves changed skin and cape settings to the Microsoft profile.
    @Override
    protected void onConfirm() {
        Skin current = getPreviewSkin();
        Skin original = getOriginalSkin();
        if (original == null || isSaving()) {
            return;
        }

        String newCapeId = selectedCape == null || selectedCape.none ? null : selectedCape.id;
        boolean skinChanged = current.model() != original.model() || current.skin() != original.skin();
        boolean capeChanged = !Objects.equals(newCapeId, originalCapeId);
        if (!skinChanged && !capeChanged) {
            closeDialog();
            return;
        }

        beginSaving();
        boolean[] skinUploaded = {false};
        Task.runAsync(Schedulers.io(), () -> {
            if (skinChanged) {
                try (InputStream input = FXUtils.getInputStreamFromImage(current.skin(), "png")) {
                    account.uploadSkin(current.model().isSlim(), input);
                }
                skinUploaded[0] = true;
            }
            if (capeChanged) {
                account.updateCape(newCapeId);
            }
        }).whenComplete(Schedulers.javafx(), error -> {
            if (error != null) {
                if (skinUploaded[0]) {
                    // The skin write already succeeded; keep only the cape
                    // change dirty so retrying does not upload it twice.
                    commitPreviewAsBaseline();
                    account.clearCache();
                    endSaving();
                    showFailure(error, i18n("account.skin.manage.partial"));
                } else {
                    finishSaveFailure(error);
                }
            } else {
                // Refresh avatars and cached textures so the account list follows
                // the saved skin immediately.
                account.clearCache();
                finishSaveSuccess();
            }
        }).start();
    }

    /// The initial skin and cape metadata loaded for a Microsoft account.
    ///
    /// @param skin  the initial skin preview
    /// @param capes the capes owned by the account
    private record ProfileData(
            Skin skin,
            @Unmodifiable List<MicrosoftService.MinecraftProfileResponseCape> capes
    ) {
    }

    /// A selectable cape plus its asynchronously loaded preview image.
    @NotNullByDefault
    private static final class CapeOption {
        /// The server cape id, or `null` for the synthetic "none" option.
        private final @Nullable String id;

        /// The remote texture URL, or `null` when unavailable or bundled.
        private final @Nullable String url;

        /// The bundled classpath resource, or `null` when no bundled texture exists.
        private final @Nullable String resourcePath;

        /// The localized title.
        private final String title;

        /// The localized secondary description.
        private final String subtitle;

        /// Whether this is the synthetic "no cape" option.
        private final boolean none;

        /// The loaded preview image, or `null` while loading/unavailable.
        private final ObjectProperty<@Nullable Image> image = new SimpleObjectProperty<>();

        /// Whether the preview image is still loading.
        private final BooleanProperty imageLoading = new SimpleBooleanProperty(false);

        /// Creates a cape option backed by a server record.
        ///
        /// @param id           the cape id
        /// @param url          the remote texture URL
        /// @param resourcePath the bundled resource path
        /// @param title        the localized title
        /// @param subtitle     the localized description
        private CapeOption(
                @Nullable String id,
                @Nullable String url,
                @Nullable String resourcePath,
                String title,
                String subtitle
        ) {
            this(id, url, resourcePath, title, subtitle, false);
        }

        /// Creates a cape option, optionally as the synthetic "none" entry.
        ///
        /// @param id           the cape id
        /// @param url          the remote texture URL
        /// @param resourcePath the bundled resource path
        /// @param title        the localized title
        /// @param subtitle     the localized description
        /// @param none         whether this option represents no cape
        private CapeOption(
                @Nullable String id,
                @Nullable String url,
                @Nullable String resourcePath,
                String title,
                String subtitle,
                boolean none
        ) {
            this.id = id;
            this.url = url;
            this.resourcePath = resourcePath;
            this.title = title;
            this.subtitle = subtitle;
            this.none = none;
            this.imageLoading.set(!none);
        }

        /// Creates the synthetic "no cape" option.
        ///
        /// @param title    the localized title
        /// @param subtitle the localized description
        /// @return the "none" option
        private static CapeOption none(String title, String subtitle) {
            return new CapeOption(null, null, null, title, subtitle, true);
        }
    }
}
