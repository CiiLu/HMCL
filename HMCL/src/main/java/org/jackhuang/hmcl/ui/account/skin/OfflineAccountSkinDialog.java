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

import com.jfoenix.controls.JFXButton;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Insets;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.TransferMode;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import org.jackhuang.hmcl.auth.offline.LoadedOfflineSkin;
import org.jackhuang.hmcl.auth.offline.OfflineAccount;
import org.jackhuang.hmcl.auth.offline.OfflineSkinConfig;
import org.jackhuang.hmcl.game.TexturesLoader;
import org.jackhuang.hmcl.game.skin.Skin;
import org.jackhuang.hmcl.game.skin.SkinModel;
import org.jackhuang.hmcl.task.Schedulers;
import org.jackhuang.hmcl.task.Task;
import org.jackhuang.hmcl.ui.Controllers;
import org.jackhuang.hmcl.ui.FXUtils;
import org.jackhuang.hmcl.ui.SVG;
import org.jackhuang.hmcl.util.io.FileUtils;
import org.jackhuang.hmcl.util.skin.InvalidSkinException;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Objects;

import static org.jackhuang.hmcl.util.i18n.I18n.i18n;
import static org.jackhuang.hmcl.util.logging.Logger.LOG;

/// Skin management dialog for offline accounts.
///
/// It shares the preview, model and current-skin controls with the Microsoft
/// dialog, but replaces the cape list with a single upload card. That card has
/// an empty mode (an upload prompt/drop target) and an uploaded-cape mode
/// (a crisp preview that can be replaced or removed). Local cape paths are
/// persisted in [OfflineSkinConfig] and can be
/// removed without deleting the user's original file.
@NotNullByDefault
public final class OfflineAccountSkinDialog extends SkinDialogBase<OfflineAccount> {
    /// Width of the crisp uploaded-cape preview.
    private static final int CAPE_PREVIEW_WIDTH = 40;

    /// Height of the crisp uploaded-cape preview.
    private static final int CAPE_PREVIEW_HEIGHT = 68;

    /// Fixed height of the upload card in both its empty and uploaded modes.
    private static final double UPLOAD_CARD_HEIGHT = 118;

    /// Whether an uploaded cape is currently configured.
    private final BooleanProperty capePresent = new SimpleBooleanProperty(false);

    /// The single clickable/drop-enabled upload card; it stays the same node
    /// while switching between its empty and uploaded modes.
    private final StackPane capeUploadCard = new StackPane();

    /// The icon/preview and text block inside the upload card.
    private final HBox capeCardContent = new HBox();

    /// The upload illustration shown inside the card when no cape is configured.
    private final StackPane emptyCapeGraphic = new StackPane();

    /// The preview image of the uploaded cape.
    private final ImageView uploadedCapePreview = new ImageView();

    /// The card title: an upload prompt when empty, or the cape's display name.
    private final Label capeCardTitle = new Label();

    /// The card description: upload/drop instructions, or the cape's dimensions and size.
    private final Label capeCardDescription = new Label();

    /// The card hint: recommended texture size, or how to replace the uploaded cape.
    private final Label capeCardHint = new Label();

    /// The button that removes the uploaded cape from the configuration.
    private final JFXButton removeCapeButton = new JFXButton();

    /// The configured local cape path copied into the dialog state.
    private @Nullable String selectedCapePath;

    /// The local skin path currently selected in the dialog.
    private @Nullable String selectedSkinPath;

    /// The account's original local cape path.
    private @Nullable String originalCapePath;

    /// The account's original local skin path.
    private @Nullable String originalSkinPath;

    /// The account's original skin type.
    private OfflineSkinConfig.Type originalType = OfflineSkinConfig.Type.DEFAULT;

    /// The account's original model.
    private SkinModel originalModel = SkinModel.WIDE;

    /// Whether the user chose a new skin file during this dialog session.
    private boolean skinChanged;

    /// Creates and starts loading an offline account skin dialog.
    ///
    /// @param account the offline account to edit
    public OfflineAccountSkinDialog(OfflineAccount account) {
        super(account);
        setCurrentSkinSource(i18n("account.skin.source.loading"));
        setRightContent(createCapeUploadContent());
        loadOfflineSkin();
    }

    /// Loads the current skin and cape from the account configuration.
    private void loadOfflineSkin() {
        startLoading();
        Task.supplyAsync(Schedulers.io(), this::loadOfflineData)
                .whenComplete(Schedulers.javafx(), (data, error) -> {
                    if (error != null) {
                        markLoadFailed(error, this::loadOfflineSkin);
                    } else if (data != null) {
                        applyOfflineData(data);
                    }
                })
                .start();
    }

    /// Reads the existing offline skin and cape without failing on a stale file.
    ///
    /// @return the loaded skin, selected cape path and an optional warning
    /// @throws Exception if an unexpected loading failure occurs
    private OfflineData loadOfflineData() throws Exception {
        OfflineSkinConfig config = account.getSkin();
        OfflineSkinConfig.Type type = config == null ? OfflineSkinConfig.Type.DEFAULT : config.type();
        String configuredSkinPath = config == null ? null : config.localSkinPath();
        String configuredCapePath = config == null ? null : config.localCapePath();

        TexturesLoader.LoadedTexture fallback = TexturesLoader.getDefaultSkin(account.getProfileID());
        SkinModel model = config != null ? config.textureModel() : TexturesLoader.getDefaultModel(account.getProfileID());
        Image skinImage = null;

        if (config != null && type != OfflineSkinConfig.Type.DEFAULT) {
            // Loading only the skin isolates us from a missing cape file.
            OfflineSkinConfig skinOnly = new OfflineSkinConfig(type, config.textureModel(), configuredSkinPath, null);
            try {
                LoadedOfflineSkin loaded = skinOnly.load().run();
                if (loaded != null && loaded.skin() != null) {
                    skinImage = loaded.skin().image();
                    if (loaded.model() != null) {
                        model = loaded.model();
                    }
                }
            } catch (Exception e) {
                LOG.warning("Failed to load offline skin, using fallback", e);
            }
        }
        if (skinImage == null) {
            skinImage = fallback.image();
            model = config != null ? config.textureModel() : TexturesLoader.getDefaultModel(account.getProfileID());
        }

        Image capeImage = null;
        Path capePath = FileUtils.tryGetPath(configuredCapePath).orElse(null);
        if (capePath != null) {
            try {
                capeImage = SkinImageSupport.loadCape(capePath);
            } catch (Exception e) {
                LOG.warning("Failed to load offline cape image: " + capePath, e);
                return new OfflineData(type, configuredSkinPath, configuredCapePath, model, skinImage, null, null, true);
            }
        }

        return new OfflineData(
                type,
                configuredSkinPath,
                configuredCapePath,
                model,
                skinImage,
                capeImage,
                capePath,
                false
        );
    }

    /// Applies loaded offline skin data to the preview and cape card.
    ///
    /// @param data the loaded offline skin data
    private void applyOfflineData(OfflineData data) {
        originalType = data.type();
        originalModel = data.model();
        originalSkinPath = data.skinPath();
        originalCapePath = data.capePath();
        selectedSkinPath = data.skinPath();
        selectedCapePath = data.capePath();
        skinChanged = false;

        setCurrentSkinSource(sourceLabelFor(data.type()));
        setInitialSkin(new Skin(data.model(), data.skinImage(), data.capeImage()));
        setUploadedCape(data.capeImage(), data.resolvedCapePath());
        markReady();

        if (data.capeLoadFailed()) {
            Controllers.showToast(i18n("account.skin.cape.load_failed"));
        }
    }

    /// Returns the label describing where the current offline skin comes from.
    ///
    /// @param type the configured skin type
    /// @return the localized source description
    private static String sourceLabelFor(OfflineSkinConfig.Type type) {
        if (type == OfflineSkinConfig.Type.LOCAL_FILE) {
            return i18n("account.skin.source.local");
        }
        if (type == OfflineSkinConfig.Type.DEFAULT) {
            return i18n("account.skin.source.default");
        }
        return i18n("account.skin.source.builtin");
    }

    /// Remembers the selected skin file so it can be persisted as a local skin.
    @Override
    protected void onSkinChosen(Path path, Image image) {
        skinChanged = true;
        selectedSkinPath = path.toString();
        setCurrentSkinSource(i18n("account.skin.source.local"));
    }

    /// Builds the upload heading and the single upload card.
    ///
    /// @return the right-column content
    private VBox createCapeUploadContent() {
        Label title = new Label(i18n("account.skin.cape.upload.title"));
        title.getStyleClass().add("skin-cape-title");
        HBox heading = new HBox(7, SVG.APPAREL.createIcon(18), title);
        heading.getStyleClass().add("skin-cape-heading");
        heading.setAlignment(Pos.CENTER_LEFT);

        Label subtitle = new Label(i18n("account.skin.cape.upload.description"));
        subtitle.getStyleClass().add("skin-cape-subtitle");
        subtitle.setTextOverrun(OverrunStyle.ELLIPSIS);
        subtitle.setMaxWidth(Double.MAX_VALUE);
        VBox.setMargin(subtitle, new Insets(2, 0, 0, 0));

        configureCapeUploadCard();
        VBox.setMargin(capeUploadCard, new Insets(8, 0, 0, 0));

        VBox content = new VBox(0, heading, subtitle, capeUploadCard);
        content.getStyleClass().add("skin-cape-pane");
        content.setMaxHeight(Double.MAX_VALUE);
        content.setPadding(new Insets(6, 0, 0, 0));
        return content;
    }

    /// Builds the single upload card shared by its empty and uploaded modes.
    ///
    /// The root node, its size, position and click/drop/keyboard behavior stay
    /// the same in both modes. Switching modes only swaps the preview/icon,
    /// labels and delete-button visibility inside this card.
    private void configureCapeUploadCard() {
        emptyCapeGraphic.getChildren().add(SkinIcons.capeUpload(0.54));
        emptyCapeGraphic.getStyleClass().add("cape-option-icon");
        emptyCapeGraphic.setMinSize(48, 70);
        emptyCapeGraphic.setPrefSize(48, 70);
        emptyCapeGraphic.setMaxSize(48, 70);

        uploadedCapePreview.getStyleClass().add("uploaded-cape-preview");
        uploadedCapePreview.setPreserveRatio(false);
        uploadedCapePreview.setSmooth(false);
        uploadedCapePreview.setFitWidth(CAPE_PREVIEW_WIDTH);
        uploadedCapePreview.setFitHeight(CAPE_PREVIEW_HEIGHT);

        StackPane previewBox = new StackPane(uploadedCapePreview, emptyCapeGraphic);
        previewBox.getStyleClass().add("cape-option-icon");
        previewBox.setMinSize(48, 70);
        previewBox.setPrefSize(48, 70);
        previewBox.setMaxSize(48, 70);

        capeCardTitle.getStyleClass().add("uploaded-cape-name");
        capeCardDescription.getStyleClass().add("uploaded-cape-details");
        capeCardHint.getStyleClass().add("cape-card-hint");
        VBox labels = new VBox(3, capeCardTitle, capeCardDescription, capeCardHint);
        labels.setAlignment(Pos.CENTER_LEFT);
        labels.setMinWidth(0);
        HBox.setHgrow(labels, Priority.ALWAYS);

        capeCardContent.getChildren().setAll(previewBox, labels);
        capeCardContent.setSpacing(11);
        capeCardContent.getStyleClass().add("uploaded-cape-content");
        capeCardContent.setAlignment(Pos.CENTER_LEFT);

        removeCapeButton.getStyleClass().add("cape-delete-button");
        removeCapeButton.setId("skinDialogCapeRemove");
        removeCapeButton.setGraphic(SVG.DELETE.createIcon(17));
        removeCapeButton.setAccessibleText(i18n("account.skin.cape.uploaded.remove"));
        removeCapeButton.setFocusTraversable(true);
        FXUtils.installFastTooltip(removeCapeButton, i18n("account.skin.cape.uploaded.remove"));
        removeCapeButton.setOnAction(event -> clearCape());

        capeUploadCard.setId("skinDialogCapeUpload");
        capeUploadCard.getStyleClass().addAll(
                "uploaded-cape-card", "cape-upload-card", "cape-replace-card");
        capeUploadCard.setMinHeight(UPLOAD_CARD_HEIGHT);
        capeUploadCard.setPrefHeight(UPLOAD_CARD_HEIGHT);
        capeUploadCard.setMaxHeight(UPLOAD_CARD_HEIGHT);
        capeUploadCard.setMaxWidth(Double.MAX_VALUE);
        capeUploadCard.setAlignment(Pos.CENTER_LEFT);
        capeUploadCard.getChildren().addAll(capeCardContent, removeCapeButton);
        StackPane.setAlignment(removeCapeButton, Pos.TOP_RIGHT);
        StackPane.setMargin(removeCapeButton, new Insets(6, 6, 0, 0));
        capeUploadCard.setFocusTraversable(true);
        capeUploadCard.setAccessibleRole(AccessibleRole.BUTTON);

        capeUploadCard.setOnMouseClicked(event -> {
            if (event.getButton() != MouseButton.PRIMARY
                    || (removeCapeButton.isVisible() && isInside(removeCapeButton, event))) {
                return;
            }
            capeUploadCard.requestFocus();
            chooseCapeFile();
            event.consume();
        });
        capeUploadCard.setOnKeyPressed(event -> {
            if (removeCapeButton.isFocused()) {
                return;
            }
            if (event.getCode() == KeyCode.SPACE || event.getCode() == KeyCode.ENTER) {
                chooseCapeFile();
                event.consume();
            } else if (capePresent.get()
                    && (event.getCode() == KeyCode.DELETE || event.getCode() == KeyCode.BACK_SPACE)) {
                clearCape();
                event.consume();
            }
        });
        installCapeDropTarget(capeUploadCard);
        setUploadedCape(null, null);
    }

    /// Installs PNG drag-and-drop handlers on a cape upload target.
    ///
    /// @param target the upload card
    private void installCapeDropTarget(Node target) {
        target.setOnDragOver(event -> {
            if (hasPngFile(event.getDragboard())) {
                event.acceptTransferModes(TransferMode.COPY);
                setDropHighlight(target, true);
            } else {
                setDropHighlight(target, false);
            }
            event.consume();
        });
        target.setOnDragEntered(event -> {
            if (hasPngFile(event.getDragboard())) {
                setDropHighlight(target, true);
            }
        });
        target.setOnDragExited(event -> setDropHighlight(target, false));
        target.setOnDragDropped(event -> {
            setDropHighlight(target, false);
            if (event.getDragboard().hasFiles() && !event.getDragboard().getFiles().isEmpty()) {
                Path path = event.getDragboard().getFiles().get(0).toPath();
                boolean accepted = SkinImageSupport.isPng(path);
                if (accepted) {
                    loadCapeFile(path);
                }
                event.setDropCompleted(accepted);
            } else {
                event.setDropCompleted(false);
            }
            event.consume();
        });
    }

    /// Toggles the drag-over highlight on a cape upload target.
    ///
    /// @param target the target node
    /// @param active whether a compatible file is being dragged over it
    private static void setDropHighlight(Node target, boolean active) {
        target.getStyleClass().remove("cape-drop-active");
        if (active) {
            target.getStyleClass().add("cape-drop-active");
        }
    }

    /// Returns whether a mouse event lies inside the given node.
    ///
    /// @param node  the node to test
    /// @param event the mouse event
    /// @return `true` when the event coordinates fall within the node's scene bounds
    private static boolean isInside(Node node, javafx.scene.input.MouseEvent event) {
        Bounds bounds = node.localToScene(node.getBoundsInLocal());
        return bounds.contains(event.getSceneX(), event.getSceneY());
    }

    /// Opens a file chooser for a PNG cape texture.
    private void chooseCapeFile() {
        if (!isReady() || isSaving()) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle(i18n("account.skin.manage.select.cape"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(i18n("account.cape.file"), "*.png"));
        Path selected = Controllers.showOpenDialog(chooser);
        if (selected != null) {
            loadCapeFile(selected);
        }
    }

    /// Validates and applies a newly chosen cape file.
    ///
    /// @param path the selected PNG file
    private void loadCapeFile(Path path) {
        if (!isReady() || isSaving()) {
            return;
        }
        if (!SkinImageSupport.isPng(path)) {
            showImageError(true, new IOException("Not a PNG file"));
            return;
        }
        try {
            Image image = SkinImageSupport.loadCape(path);
            selectedCapePath = path.toString();
            setUploadedCape(image, path);
            updatePreviewCape(image);
        } catch (InvalidSkinException e) {
            showImageError(true, e);
        } catch (Exception e) {
            LOG.warning("Failed to load cape image: " + path, e);
            showImageError(true, e);
        }
    }

    /// Switches the upload card between its empty and uploaded modes.
    ///
    /// The same card node stays in place at the same size; only its preview,
    /// copy, delete button and mode style classes change.
    ///
    /// @param image the loaded cape image, or `null` when none is configured
    /// @param path  the local file path backing the image
    private void setUploadedCape(@Nullable Image image, @Nullable Path path) {
        boolean present = image != null;
        capePresent.set(present);
        capeUploadCard.getStyleClass().removeAll("cape-empty-mode", "cape-uploaded-mode");
        capeUploadCard.getStyleClass().add(present ? "cape-uploaded-mode" : "cape-empty-mode");
        capeUploadCard.setAlignment(present ? Pos.CENTER_LEFT : Pos.CENTER);
        capeCardContent.setMaxWidth(present ? Double.MAX_VALUE : Region.USE_PREF_SIZE);
        uploadedCapePreview.setImage(present
                ? SkinImageSupport.createCapePreview(image, CAPE_PREVIEW_WIDTH, CAPE_PREVIEW_HEIGHT)
                : null);
        uploadedCapePreview.setVisible(present);
        emptyCapeGraphic.setVisible(!present);
        emptyCapeGraphic.setManaged(!present);
        removeCapeButton.setVisible(present);
        removeCapeButton.setManaged(present);
        if (present) {
            capeCardTitle.setText(i18n("account.skin.cape.uploaded.name"));
            capeCardDescription.setText(SkinImageSupport.describeTexture(image, SkinImageSupport.fileSize(path)));
            capeCardHint.setText(i18n("account.skin.cape.replace"));
            capeUploadCard.setAccessibleText(
                    i18n("account.skin.cape.uploaded.name") + " " + i18n("account.skin.cape.replace"));
        } else {
            capeCardTitle.setText(i18n("account.skin.cape.upload.choose"));
            capeCardDescription.setText(i18n("account.skin.cape.upload.drop"));
            capeCardHint.setText(i18n("account.skin.cape.upload.hint"));
            capeUploadCard.setAccessibleText(
                    i18n("account.skin.cape.upload.choose") + " " + i18n("account.skin.cape.upload.drop"));
        }
    }

    /// Removes the configured cape from the dialog and preview without deleting
    /// the user's underlying file.
    private void clearCape() {
        if (!isReady() || isSaving()) {
            return;
        }
        selectedCapePath = null;
        setUploadedCape(null, null);
        updatePreviewCape(null);
        javafx.application.Platform.runLater(capeUploadCard::requestFocus);
    }

    /// Returns whether a dragboard carries a PNG file.
    ///
    /// @param dragboard the dragboard to inspect
    /// @return `true` when a PNG file is available
    private static boolean hasPngFile(@Nullable javafx.scene.input.Dragboard dragboard) {
        return dragboard != null
                && dragboard.hasFiles()
                && !dragboard.getFiles().isEmpty()
                && SkinImageSupport.isPng(dragboard.getFiles().get(0).toPath());
    }

    /// Persists the selected offline skin, model and cape.
    @Override
    protected void onConfirm() {
        if (isSaving()) {
            return;
        }
        Skin preview = getPreviewSkin();
        boolean modelChanged = preview.model() != originalModel;
        boolean capeChanged = !Objects.equals(selectedCapePath, originalCapePath);
        if (!skinChanged && !modelChanged && !capeChanged) {
            closeDialog();
            return;
        }

        OfflineSkinConfig.Type type;
        String skinPath;
        if (skinChanged) {
            type = OfflineSkinConfig.Type.LOCAL_FILE;
            skinPath = selectedSkinPath;
        } else {
            type = originalType;
            skinPath = originalSkinPath;
        }
        OfflineSkinConfig config = new OfflineSkinConfig(type, preview.model(), skinPath, selectedCapePath);

        beginSaving();
        try {
            account.setSkin(config);
        } catch (Exception e) {
            finishSaveFailure(e);
            return;
        }
        finishSaveSuccess();
    }

    /// The loaded state of an offline account's skin and cape.
    ///
    /// @param type            the configured skin type
    /// @param skinPath        the configured local skin path
    /// @param capePath        the configured local cape path
    /// @param model           the resolved skin model
    /// @param skinImage       the resolved skin image
    /// @param capeImage       the loaded cape image, or `null`
    /// @param resolvedCapePath the resolved local cape path, or `null`
    /// @param capeLoadFailed  whether the configured cape file failed to load
    private record OfflineData(
            OfflineSkinConfig.Type type,
            @Nullable String skinPath,
            @Nullable String capePath,
            SkinModel model,
            Image skinImage,
            @Nullable Image capeImage,
            @Nullable Path resolvedCapePath,
            boolean capeLoadFailed
    ) {
    }
}
