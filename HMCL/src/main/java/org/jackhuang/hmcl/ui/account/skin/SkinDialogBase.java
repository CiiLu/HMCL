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
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.Image;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import org.jackhuang.hmcl.auth.Account;
import org.jackhuang.hmcl.auth.offline.OfflineAccount;
import org.jackhuang.hmcl.game.TexturesLoader;
import org.jackhuang.hmcl.game.skin.Skin;
import org.jackhuang.hmcl.game.skin.SkinModel;
import org.jackhuang.hmcl.setting.Accounts;
import org.jackhuang.hmcl.ui.Controllers;
import org.jackhuang.hmcl.ui.FXUtils;
import org.jackhuang.hmcl.ui.SVG;
import org.jackhuang.hmcl.ui.construct.DialogCloseEvent;
import org.jackhuang.hmcl.ui.construct.MessageDialogPane;
import org.jackhuang.hmcl.ui.construct.SpinnerPane;
import org.jackhuang.hmcl.util.StringUtils;
import org.jackhuang.hmcl.util.skin.InvalidSkinException;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;

import static org.jackhuang.hmcl.util.i18n.I18n.i18n;
import static org.jackhuang.hmcl.util.logging.Logger.LOG;

/// Shared implementation of the modal skin management dialogs.
///
/// The dialog contains a header with the account identity, a scenic 3D preview
/// with model and skin controls, an account-specific right column for capes,
/// and a footer with confirm and cancel actions. Subclasses load the initial
/// account textures and implement persistence of the selected cape.
///
/// @param <T> the account type managed by this dialog
@NotNullByDefault
public abstract class SkinDialogBase<T extends Account> extends VBox {
    /// Fixed dialog width in JavaFX pixels.
    public static final double DIALOG_WIDTH = 560;

    /// Fixed preview column width in JavaFX pixels.
    private static final double LEFT_COLUMN_WIDTH = SkinPreviewPane.PREVIEW_WIDTH;

    /// Horizontal gap between the preview and cape columns.
    private static final double COLUMN_GAP = 20;

    /// Horizontal dialog padding.
    private static final double HORIZONTAL_PADDING = 16;

    /// The account whose skin is being managed.
    protected final T account;

    /// Whether account textures have loaded and editing is allowed.
    private final BooleanProperty ready = new SimpleBooleanProperty(false);

    /// Whether a save request is currently in flight.
    private final BooleanProperty saving = new SimpleBooleanProperty(false);

    /// Whether the current account permits changing its skin texture.
    private final BooleanProperty skinEditingAllowed = new SimpleBooleanProperty(true);

    /// True while either loading or saving prevents editing.
    private final BooleanBinding controlsDisabled = Bindings.createBooleanBinding(
            () -> !ready.get() || saving.get(),
            ready,
            saving
    );

    /// True while skin controls and confirmation must be unavailable.
    private final BooleanBinding skinControlsDisabled = Bindings.createBooleanBinding(
            () -> !ready.get() || saving.get() || !skinEditingAllowed.get(),
            ready,
            saving,
            skinEditingAllowed
    );

    /// The skin currently shown in the preview, including unsaved edits.
    private final ObjectProperty<Skin> previewSkin = new SimpleObjectProperty<>();

    /// The skin that was loaded from the account before any edits.
    private @Nullable Skin originalSkin;

    /// The scenic 3D preview.
    private final SkinPreviewPane previewPane;

    /// The account avatar in the dialog header.
    private final SkinAvatar accountAvatar;

    /// The avatar next to the current skin labels.
    private final SkinAvatar currentSkinAvatar;

    /// The source description shown below the current skin name.
    private final Label currentSkinSourceLabel = new Label();

    /// The button that lets the user choose a new skin file.
    private final JFXButton changeSkinButton = new JFXButton(i18n("account.skin.change"));

    /// The classic player model radio option.
    private final ToggleButton classicModelButton = new ToggleButton();

    /// The slim player model radio option.
    private final ToggleButton slimModelButton = new ToggleButton();

    /// The container that shows loading, failure, or account-specific cape content.
    private final SpinnerPane rightSpinner = new SpinnerPane();

    /// The close button in the dialog header.
    private final JFXButton closeButton = new JFXButton();

    /// The cancel button in the dialog footer.
    private final JFXButton cancelButton = new JFXButton(i18n("button.cancel"));

    /// The confirm button in the dialog footer.
    private final JFXButton confirmButton = new JFXButton(i18n("button.confirm"));

    /// The retry action installed by a failed load.
    private @Nullable Runnable retryAction;

    /// Guards programmatic model radio updates.
    private boolean syncingModelButtons;

    /// Creates the dialog shell with a fallback preview while account data loads.
    ///
    /// @param account the account being edited
    protected SkinDialogBase(T account) {
        this.account = account;

        getStyleClass().add("skin-dialog");
        setPrefWidth(DIALOG_WIDTH);
        setMinWidth(DIALOG_WIDTH);
        setMaxWidth(DIALOG_WIDTH);
        setFillWidth(true);
        setFocusTraversable(true);

        TexturesLoader.LoadedTexture fallback = TexturesLoader.getDefaultSkin(account.getProfileID());
        SkinModel fallbackModel = TexturesLoader.getDefaultModel(account.getProfileID());
        Skin initialPreview = new Skin(fallbackModel, fallback.image(), null);

        previewPane = new SkinPreviewPane(initialPreview.skin(), this::loadSkinFile);
        previewPane.setId("skinDialogPreview");
        accountAvatar = new SkinAvatar(SkinAvatar.ACCOUNT_SIZE);
        currentSkinAvatar = new SkinAvatar(SkinAvatar.CURRENT_SKIN_SIZE);

        getChildren().addAll(
                createHeader(),
                createBody(),
                createFooter()
        );

        setPreviewSkinInternal(initialPreview);
        previewPane.setLoading(true);
        rightSpinner.showSpinner();
        rightSpinner.setOnFailedAction(event -> {
            if (retryAction != null) {
                retryAction.run();
            }
        });
        FXUtils.onEscPressed(this, this::requestClose);
    }

    /// Creates the dialog header with the account avatar, name, type and close button.
    ///
    /// @return the configured header
    private HBox createHeader() {
        Label nameLabel = new Label(account.getProfileName());
        nameLabel.getStyleClass().add("skin-dialog-account-name");
        nameLabel.setMaxWidth(Double.MAX_VALUE);
        nameLabel.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);

        Label loginTypeLabel = new Label(getAccountTypeDescription());
        loginTypeLabel.getStyleClass().add("skin-dialog-account-type");

        VBox identity = new VBox(1, nameLabel, loginTypeLabel);
        identity.setAlignment(Pos.CENTER_LEFT);
        identity.setMinWidth(0);
        HBox.setHgrow(identity, Priority.ALWAYS);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        closeButton.getStyleClass().add("skin-dialog-close");
        closeButton.setGraphic(SVG.CLOSE.createIcon(18));
        closeButton.setFocusTraversable(true);
        closeButton.setAccessibleText(i18n("button.close"));
        FXUtils.installFastTooltip(closeButton, i18n("button.close"));
        closeButton.setOnAction(event -> requestClose());
        closeButton.disableProperty().bind(saving);

        HBox header = new HBox(12, accountAvatar, identity, spacer, closeButton);
        header.getStyleClass().add("skin-dialog-header");
        header.setAlignment(Pos.CENTER_LEFT);
        return header;
    }

    /// Creates the two-column dialog body.
    ///
    /// @return the configured body
    private HBox createBody() {
        VBox left = new VBox();
        left.setMinWidth(LEFT_COLUMN_WIDTH);
        left.setPrefWidth(LEFT_COLUMN_WIDTH);
        left.setMaxWidth(LEFT_COLUMN_WIDTH);
        left.getStyleClass().add("skin-dialog-left");

        VBox.setMargin(previewPane, new Insets(0, 0, 8, 0));
        left.getChildren().add(previewPane);
        left.getChildren().add(createModelSection());
        left.getChildren().add(createDivider());
        left.getChildren().add(createCurrentSkinSection());

        rightSpinner.getStyleClass().add("skin-dialog-right");
        rightSpinner.setMinWidth(0);
        rightSpinner.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        VBox.setVgrow(rightSpinner, Priority.ALWAYS);

        HBox body = new HBox(COLUMN_GAP, left, rightSpinner);
        body.getStyleClass().add("skin-dialog-body");
        body.setAlignment(Pos.TOP_LEFT);
        body.setPadding(new Insets(0, HORIZONTAL_PADDING, 4, HORIZONTAL_PADDING));
        HBox.setHgrow(rightSpinner, Priority.ALWAYS);
        return body;
    }

    /// Creates the model heading and exclusive model options.
    ///
    /// @return the model section
    private VBox createModelSection() {
        Label heading = new Label(i18n("account.skin.model.title"));
        heading.getStyleClass().add("skin-section-title");

        StackPane help = new StackPane(SVG.HELP.createIcon(14));
        help.getStyleClass().add("skin-model-help");
        FXUtils.installFastTooltip(help, i18n("account.skin.model.help"));
        HBox.setMargin(help, new Insets(0, 0, 0, 2));

        HBox headingRow = new HBox(5, heading, help);
        headingRow.setAlignment(Pos.CENTER_LEFT);

        configureModelOption(classicModelButton, SkinModel.WIDE, i18n("account.skin.model.classic"), i18n("account.skin.model.classic.description"));
        configureModelOption(slimModelButton, SkinModel.SLIM, i18n("account.skin.model.slim"), i18n("account.skin.model.slim.description"));

        HBox options = new HBox(20, classicModelButton, slimModelButton);
        options.setAlignment(Pos.CENTER_LEFT);
        options.getStyleClass().add("skin-model-options");
        VBox.setMargin(options, new Insets(4, 0, 0, 0));

        VBox section = new VBox(headingRow, options);
        section.getStyleClass().add("skin-model-section");
        return section;
    }

    /// Configures one model radio option and its selection handler.
    ///
    /// @param button       the toggle button acting as a radio option
    /// @param model        the model represented by the option
    /// @param title        the localized option title
    /// @param description  the localized secondary description
    private void configureModelOption(ToggleButton button, SkinModel model, String title, String description) {
        button.getStyleClass().add("skin-model-option");
        button.setUserData(model);
        button.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        button.setFocusTraversable(true);
        button.disableProperty().bind(skinControlsDisabled);
        button.setAccessibleRole(AccessibleRole.RADIO_BUTTON);
        button.setAccessibleText(title + " " + description);

        Region dot = new Region();
        dot.getStyleClass().add("skin-model-radio-dot");
        StackPane radio = new StackPane(dot);
        radio.getStyleClass().add("skin-model-radio");
        radio.setMouseTransparent(true);

        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("skin-model-option-title");
        Label descriptionLabel = new Label(description);
        descriptionLabel.getStyleClass().add("skin-model-option-description");
        VBox labels = new VBox(0, titleLabel, descriptionLabel);
        labels.setAlignment(Pos.CENTER_LEFT);

        HBox content = new HBox(9, radio, labels);
        content.setAlignment(Pos.CENTER_LEFT);
        button.setGraphic(content);
        button.setOnAction(event -> chooseModel(model));
    }

    /// Creates the thin divider between model and current-skin controls.
    ///
    /// @return the divider
    private Region createDivider() {
        Region divider = new Region();
        divider.getStyleClass().add("skin-dialog-divider");
        divider.setMinHeight(1);
        divider.setPrefHeight(1);
        divider.setMaxHeight(1);
        VBox.setMargin(divider, new Insets(5, 0, 5, 0));
        return divider;
    }

    /// Creates the current-skin heading, identity and change button.
    ///
    /// @return the current-skin section
    private VBox createCurrentSkinSection() {
        Label heading = new Label(i18n("account.skin.current"));
        heading.getStyleClass().add("skin-section-title");

        Label nameLabel = new Label(account.getProfileName());
        nameLabel.getStyleClass().add("skin-current-name");
        nameLabel.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
        nameLabel.setMaxWidth(Double.MAX_VALUE);

        currentSkinSourceLabel.getStyleClass().add("skin-current-source");
        currentSkinSourceLabel.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
        currentSkinSourceLabel.setMaxWidth(Double.MAX_VALUE);

        VBox labels = new VBox(1, nameLabel, currentSkinSourceLabel);
        labels.setAlignment(Pos.CENTER_LEFT);
        labels.setMinWidth(0);
        HBox.setHgrow(labels, Priority.ALWAYS);

        changeSkinButton.getStyleClass().add("skin-change-button");
        changeSkinButton.setId("skinDialogChangeSkin");
        changeSkinButton.setGraphic(SVG.REFRESH.createIcon(14));
        changeSkinButton.setContentDisplay(ContentDisplay.LEFT);
        changeSkinButton.setGraphicTextGap(5);
        changeSkinButton.setMinWidth(Region.USE_PREF_SIZE);
        changeSkinButton.setFocusTraversable(true);
        changeSkinButton.setOnAction(event -> chooseSkinFile());
        changeSkinButton.disableProperty().bind(skinControlsDisabled);
        FXUtils.installFastTooltip(changeSkinButton, i18n("account.skin.change.tooltip"));

        HBox row = new HBox(8, currentSkinAvatar, labels, changeSkinButton);
        row.getStyleClass().add("skin-current-row");
        row.setAlignment(Pos.CENTER_LEFT);

        VBox section = new VBox(3, heading, row);
        section.getStyleClass().add("skin-current-section");
        return section;
    }

    /// Creates the footer with cancel and confirm actions.
    ///
    /// @return the configured footer
    private HBox createFooter() {
        cancelButton.getStyleClass().addAll("skin-dialog-button", "skin-dialog-cancel");
        cancelButton.setId("skinDialogCancel");
        cancelButton.setFocusTraversable(true);
        cancelButton.setOnAction(event -> requestClose());
        cancelButton.disableProperty().bind(saving);

        confirmButton.getStyleClass().addAll("skin-dialog-button", "skin-dialog-confirm");
        confirmButton.setId("skinDialogConfirm");
        confirmButton.setFocusTraversable(true);
        confirmButton.setOnAction(event -> {
            if (ready.get() && !saving.get()) {
                onConfirm();
            }
        });
        confirmButton.disableProperty().bind(skinControlsDisabled);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox footer = new HBox(10, spacer, cancelButton, confirmButton);
        footer.getStyleClass().add("skin-dialog-footer");
        footer.setAlignment(Pos.CENTER_RIGHT);
        return footer;
    }

    /// Returns the localized login type displayed below the account name.
    ///
    /// @return the account type description
    private String getAccountTypeDescription() {
        if (account instanceof OfflineAccount) {
            return i18n("account.skin.login.offline");
        }
        return Accounts.getLocalizedLoginTypeName(Accounts.getAccountFactory(account));
    }

    /// Opens a file chooser for a new skin texture.
    private void chooseSkinFile() {
        if (!ready.get() || saving.get()) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle(i18n("account.skin.manage.select.skin"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(i18n("account.skin.file"), "*.png"));
        Path selected = Controllers.showOpenDialog(chooser);
        if (selected != null) {
            loadSkinFile(selected);
        }
    }

    /// Loads, validates and applies a new skin texture.
    ///
    /// @param path the selected PNG file
    private void loadSkinFile(Path path) {
        if (!ready.get() || saving.get()) {
            return;
        }
        if (!SkinImageSupport.isPng(path)) {
            showImageError(false, new IOException("Not a PNG file"));
            return;
        }
        try {
            Image image = SkinImageSupport.loadSkin(path);
            applySkinImage(path, image);
        } catch (InvalidSkinException e) {
            showImageError(false, e);
        } catch (Exception e) {
            LOG.warning("Failed to load skin image: " + path, e);
            showImageError(false, e);
        }
    }

    /// Applies a validated skin image to the preview and notifies subclasses.
    ///
    /// @param sourcePath the selected file path
    /// @param image      the validated skin image
    private void applySkinImage(Path sourcePath, Image image) {
        Skin current = previewSkin.get();
        SkinModel detected = SkinImageSupport.detectSkinModel(image, current.model());
        setPreviewSkinInternal(new Skin(detected, image, current.cape()));
        onSkinChosen(sourcePath, image);
    }

    /// Called after the user selects a new skin texture.
    ///
    /// Subclasses can remember the selected path or update the current-skin
    /// source label. The base implementation does nothing.
    ///
    /// @param path  the chosen file
    /// @param image the validated image
    protected void onSkinChosen(Path path, Image image) {
    }

    /// Called when the user changes the selected player model.
    ///
    /// @param model the newly selected model
    protected void onModelChanged(SkinModel model) {
    }

    /// Handles a model radio option click.
    ///
    /// @param model the model represented by the clicked option
    private void chooseModel(SkinModel model) {
        if (syncingModelButtons) {
            return;
        }
        if (!ready.get() || saving.get()) {
            syncModelButtons();
            return;
        }
        Skin current = previewSkin.get();
        if (current.model() != model) {
            setPreviewSkinInternal(new Skin(model, current.skin(), current.cape()));
            onModelChanged(model);
        }
        syncModelButtons();
    }

    /// Updates both model toggle states from the preview skin.
    private void syncModelButtons() {
        syncingModelButtons = true;
        try {
            SkinModel model = previewSkin.get().model();
            classicModelButton.setSelected(model == SkinModel.WIDE);
            slimModelButton.setSelected(model == SkinModel.SLIM);
        } finally {
            syncingModelButtons = false;
        }
    }

    /// Updates the cached preview skin and all common preview widgets.
    ///
    /// @param skin the new preview state
    private void setPreviewSkinInternal(Skin skin) {
        previewSkin.set(skin);
        previewPane.setSkin(skin);
        currentSkinAvatar.setSkin(skin.skin());
        accountAvatar.setSkin(skin.skin());
        syncModelButtons();
    }

    /// Replaces only the cape shown in the preview, keeping skin and model.
    ///
    /// @param cape the new cape image, or `null` to show no cape
    protected final void updatePreviewCape(@Nullable Image cape) {
        Skin current = previewSkin.get();
        setPreviewSkinInternal(new Skin(current.model(), current.skin(), cape));
    }

    /// Replaces the initial account skin and stores it as the unedited baseline.
    ///
    /// This method must be called on the JavaFX thread before [#markReady()].
    ///
    /// @param skin the loaded account skin
    protected final void setInitialSkin(Skin skin) {
        originalSkin = skin;
        setPreviewSkinInternal(skin);
    }

    /// Returns the currently previewed skin, including unsaved changes.
    ///
    /// @return the preview skin
    protected final Skin getPreviewSkin() {
        return previewSkin.get();
    }

    /// Returns the unedited account skin, or `null` before loading completes.
    ///
    /// @return the original skin
    protected final @Nullable Skin getOriginalSkin() {
        return originalSkin;
    }

    /// Commits the current preview as the new unedited baseline.
    ///
    /// Subclasses use this after one step of a multi-step save succeeds so a
    /// retry only submits the remaining changes.
    protected final void commitPreviewAsBaseline() {
        originalSkin = previewSkin.get();
    }

    /// Updates the source description below the current skin name.
    ///
    /// @param source the localized source label
    protected final void setCurrentSkinSource(String source) {
        currentSkinSourceLabel.setText(source);
    }

    /// Enables or disables changing the skin for the current account.
    ///
    /// Authlib-injector servers may disallow skin uploads. Disabling skin
    /// editing keeps the preview and model controls read-only while still
    /// allowing account-specific cape information to be displayed.
    ///
    /// @param allowed whether skin changes are supported
    protected final void setSkinEditingAllowed(boolean allowed) {
        skinEditingAllowed.set(allowed);
    }

    /// Installs account-specific cape content in the right column.
    ///
    /// @param content the right-column content
    protected final void setRightContent(Node content) {
        content.disableProperty().bind(controlsDisabled);
        rightSpinner.setContent(content);
    }

    /// Shows the loading state for a new initial-data request.
    protected final void startLoading() {
        ready.set(false);
        originalSkin = null;
        retryAction = null;
        rightSpinner.setFailedReason(null);
        rightSpinner.showSpinner();
        previewPane.setLoading(true);
    }

    /// Marks the initial data load as complete and enables editing.
    protected final void markReady() {
        if (originalSkin == null) {
            throw new IllegalStateException("Initial skin must be set before the dialog can become ready");
        }
        ready.set(true);
        retryAction = null;
        rightSpinner.setFailedReason(null);
        rightSpinner.hideSpinner();
        previewPane.setLoading(false);
    }

    /// Shows a retryable loading failure in the right column.
    ///
    /// @param error the failure
    /// @param retry the action to retry loading
    protected final void markLoadFailed(Throwable error, Runnable retry) {
        ready.set(false);
        originalSkin = null;
        retryAction = retry;
        previewPane.setLoading(false);
        rightSpinner.setLoading(false);
        rightSpinner.setFailedReason(i18n("account.skin.load.failed", describeFailure(error)));
    }

    /// Marks the beginning of a save operation.
    protected final void beginSaving() {
        saving.set(true);
        confirmButton.setText(i18n("account.skin.manage.saving"));
    }

    /// Restores the footer button label after a save operation.
    protected final void endSaving() {
        saving.set(false);
        confirmButton.setText(i18n("button.confirm"));
    }

    /// Returns whether a save operation is in progress.
    ///
    /// @return `true` while saving
    protected final boolean isSaving() {
        return saving.get();
    }

    /// Returns whether the dialog is ready for editing.
    ///
    /// @return `true` once initial data has loaded
    protected final boolean isReady() {
        return ready.get();
    }

    /// Completes a successful save, shows a toast and closes the dialog.
    protected final void finishSaveSuccess() {
        endSaving();
        Controllers.showToast(i18n("account.skin.manage.saved"));
        closeDialog();
    }

    /// Ends a failed save and displays a localized error dialog.
    ///
    /// @param error the failure
    protected final void finishSaveFailure(Throwable error) {
        endSaving();
        showFailure(error, i18n("account.skin.manage.save.failed"));
    }

    /// Shows a localized image validation or loading error.
    ///
    /// @param cape  whether the failing image is a cape
    /// @param error the validation or loading failure
    protected final void showImageError(boolean cape, Throwable error) {
        String key;
        if (error instanceof InvalidSkinException) {
            key = cape ? "account.skin.cape.invalid_size" : "account.skin.image.invalid_size";
        } else if (error instanceof IOException) {
            key = cape ? "account.skin.cape.load_failed" : "account.skin.image.load_failed";
        } else {
            key = cape ? "account.skin.cape.load_failed" : "account.skin.image.load_failed";
        }
        Controllers.dialog(i18n(key), i18n("message.error"), MessageDialogPane.MessageType.ERROR);
    }

    /// Shows an error dialog for a failed load or save operation.
    ///
    /// @param error the failure
    /// @param title the localized error title
    protected final void showFailure(Throwable error, String title) {
        LOG.warning(title, error);
        Controllers.dialog(describeFailure(error), title, MessageDialogPane.MessageType.ERROR);
    }

    /// Produces a readable failure message for the error dialog.
    ///
    /// @param error the failure
    /// @return a localized or raw error description
    private static String describeFailure(Throwable error) {
        Throwable cause = unwrap(error);
        if (cause instanceof Exception exception && !(cause instanceof IOException)) {
            return Accounts.localizeErrorMessage(exception);
        }
        String message = cause.getMessage();
        return message == null || message.isBlank() ? StringUtils.getStackTrace(cause) : message;
    }

    /// Unwraps completion wrappers around a task failure.
    ///
    /// @param error the thrown failure
    /// @return the innermost meaningful cause
    protected static Throwable unwrap(Throwable error) {
        Throwable current = error;
        while ((current instanceof CompletionException || current instanceof ExecutionException)
                && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    /// Closes the dialog unless a save is in flight.
    private void requestClose() {
        if (saving.get()) {
            return;
        }
        closeDialog();
    }

    /// Fires the standard dialog close event.
    protected final void closeDialog() {
        fireEvent(new DialogCloseEvent());
    }

    /// Persists the user's choices. Implementations must call [#beginSaving()]
    /// before starting background work and finish with [#finishSaveSuccess()]
    /// or [#finishSaveFailure(Throwable)].
    protected abstract void onConfirm();
}
