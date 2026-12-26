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
import com.jfoenix.controls.JFXSpinner;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.control.Tooltip;
import javafx.scene.effect.BoxBlur;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import org.jackhuang.hmcl.game.skin.Skin;
import org.jackhuang.hmcl.ui.FXUtils;
import org.jackhuang.hmcl.ui.SVG;
import org.jackhuang.hmcl.ui.skin.SkinAnimationPlayer;
import org.jackhuang.hmcl.ui.skin.SkinCanvas;
import org.jackhuang.hmcl.ui.skin.animation.SkinAniRunning;
import org.jackhuang.hmcl.ui.skin.animation.SkinAniWavingArms;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.function.Consumer;

import static org.jackhuang.hmcl.util.i18n.I18n.i18n;

/// The scenic 3D skin preview used at the top of the skin management dialog.
///
/// The pane shows the player model over a landscape backdrop, supports mouse
/// dragging to rotate the model and scrolling to zoom it. Bottom-corner buttons
/// toggle the built-in waving/running idle animations and reset the preview
/// view and animation to their initial state.
@NotNullByDefault
public final class SkinPreviewPane extends StackPane {
    /// Fixed preview width in JavaFX pixels.
    public static final double PREVIEW_WIDTH = 220;

    /// Fixed preview height in JavaFX pixels.
    public static final double PREVIEW_HEIGHT = 224;

    /// The corner arc used to clip the scenic preview card.
    private static final double CORNER_DIAMETER = 24;

    /// The initial yaw offset that keeps the player's face visible while
    /// revealing the equipped cape behind the body.
    private static final double INITIAL_YAW_OFFSET = 28;

    /// Scales the player model down slightly so it fits the shorter preview card.
    private static final double INITIAL_CANVAS_SCALE = 0.86;

    /// Delay between two built-in animations while the preview is playing.
    private static final long ANIMATION_INTERVAL_NANOS = 5_000_000_000L;

    /// The 3D canvas that renders the player and selected cape.
    private final SkinCanvas canvas;

    /// The loading spinner shown while the account textures are being read.
    private final JFXSpinner spinner;

    /// The callback invoked when a PNG file is dropped onto the preview.
    private final Consumer<Path> onSkinDropped;

    /// Whether the built-in idle animation should run while the preview is attached.
    private boolean animationPlaying = true;

    /// The bottom-right button that switches between playing and static poses.
    private final JFXButton animationButton = new JFXButton();

    /// The tooltip describing the current play/pause state.
    private final Tooltip animationTooltip = new Tooltip();

    /// The bottom-left button that resets the preview view and animation.
    private final JFXButton resetButton = new JFXButton();

    /// The tooltip describing the preview reset action.
    private final Tooltip resetTooltip = new Tooltip();

    /// Creates the preview pane.
    ///
    /// @param initialSkin    the fallback skin shown before account data loads
    /// @param onSkinDropped  callback for a PNG dropped on the preview
    public SkinPreviewPane(Image initialSkin, Consumer<Path> onSkinDropped) {
        this.onSkinDropped = onSkinDropped;

        getStyleClass().add("skin-preview");
        setMinSize(PREVIEW_WIDTH, PREVIEW_HEIGHT);
        setPrefSize(PREVIEW_WIDTH, PREVIEW_HEIGHT);
        setMaxSize(PREVIEW_WIDTH, PREVIEW_HEIGHT);

        Rectangle clip = new Rectangle(PREVIEW_WIDTH, PREVIEW_HEIGHT);
        clip.setArcWidth(CORNER_DIAMETER);
        clip.setArcHeight(CORNER_DIAMETER);
        setClip(clip);

        getChildren().add(createBackdrop());
        getChildren().add(createShade());

        canvas = new SkinCanvas(initialSkin, PREVIEW_WIDTH, PREVIEW_HEIGHT, true);
        canvas.updateSkin(initialSkin, false, null);
        canvas.resetView();
        canvas.getScale().setX(INITIAL_CANVAS_SCALE);
        canvas.getScale().setY(INITIAL_CANVAS_SCALE);
        canvas.rotateBy(INITIAL_YAW_OFFSET);
        canvas.enableRotation(0.5);
        getChildren().add(canvas);

        SkinAnimationPlayer animationPlayer = canvas.getAnimationPlayer();
        animationPlayer.setInterval(ANIMATION_INTERVAL_NANOS);
        animationPlayer.addSkinAnimation(
                new SkinAniWavingArms(100, 2000, 7.5, canvas),
                new SkinAniRunning(100, 100, 30, canvas));
        // addSkinAnimation starts the player eagerly; wait until this pane is
        // attached to a scene so a closed dialog never leaves the timer running.
        animationPlayer.stop();
        resetAnimationPose();
        configureAnimationButton();
        configureResetButton();
        sceneProperty().addListener((observable, oldScene, newScene) -> {
            if (newScene == null) {
                animationPlayer.stop();
                resetAnimationPose();
            } else if (animationPlaying) {
                animationPlayer.start();
            }
        });

        spinner = new JFXSpinner();
        spinner.setPrefSize(34, 34);
        spinner.setMaxSize(34, 34);
        spinner.setMouseTransparent(true);
        spinner.setVisible(false);

        StackPane spinnerLayer = new StackPane(spinner);
        spinnerLayer.getStyleClass().add("skin-preview-spinner-layer");
        spinnerLayer.setMouseTransparent(true);
        getChildren().add(spinnerLayer);
        getChildren().addAll(animationButton, resetButton);

        installDragAndDrop();
    }

    /// Builds the bottom-right play/pause button shown above the preview.
    private void configureAnimationButton() {
        animationButton.setId("skinDialogAnimationToggle");
        animationButton.getStyleClass().add("skin-preview-animation");
        animationButton.setFocusTraversable(true);
        StackPane.setAlignment(animationButton, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(animationButton, new Insets(0, 9, 9, 0));
        Tooltip.install(animationButton, animationTooltip);
        animationButton.setOnAction(event -> toggleAnimation());
        updateAnimationButton();
    }

    /// Builds the bottom-left button that resets the preview view and animation.
    private void configureResetButton() {
        resetButton.setId("skinDialogResetPreview");
        resetButton.getStyleClass().add("skin-preview-reset");
        resetButton.setFocusTraversable(true);
        resetButton.setGraphic(SVG.RESTORE.createIcon(15));
        StackPane.setAlignment(resetButton, Pos.BOTTOM_LEFT);
        StackPane.setMargin(resetButton, new Insets(0, 0, 9, 9));
        String label = i18n("account.skin.preview.reset");
        resetButton.setAccessibleText(label);
        resetTooltip.setText(label);
        Tooltip.install(resetButton, resetTooltip);
        resetButton.setOnAction(event -> resetPreview());
    }

    /// Restores the initial preview view and animation.
    ///
    /// Rotation, zoom and the play/pause state return to the values used when
    /// the dialog opens. The currently selected skin, model and cape are kept
    /// untouched; this only resets how the already-configured preview is shown.
    public void resetPreview() {
        canvas.resetView();
        canvas.getScale().setX(INITIAL_CANVAS_SCALE);
        canvas.getScale().setY(INITIAL_CANVAS_SCALE);
        canvas.rotateBy(INITIAL_YAW_OFFSET);
        removeDropHighlight();

        SkinAnimationPlayer animationPlayer = canvas.getAnimationPlayer();
        animationPlayer.stop();
        resetAnimationPose();
        animationPlaying = true;
        if (getScene() != null) {
            animationPlayer.start();
        }
        updateAnimationButton();
    }

    /// Toggles the built-in idle animation between playing and the rest pose.
    private void toggleAnimation() {
        setAnimationPlaying(!animationPlaying);
    }

    /// Starts or pauses the built-in idle animation.
    ///
    /// Pausing immediately resets the limbs to the neutral standing pose. If the
    /// pane is not attached to a scene, the requested state is applied once it is.
    ///
    /// @param playing whether the animation should play
    public void setAnimationPlaying(boolean playing) {
        if (animationPlaying == playing) {
            updateAnimationButton();
            return;
        }
        animationPlaying = playing;
        SkinAnimationPlayer animationPlayer = canvas.getAnimationPlayer();
        if (playing) {
            if (getScene() != null) {
                animationPlayer.start();
            }
        } else {
            animationPlayer.stop();
            resetAnimationPose();
        }
        updateAnimationButton();
    }

    /// Returns whether the preview animation is currently enabled.
    ///
    /// @return `true` when the idle animation is enabled, `false` for a static preview
    public boolean isAnimationPlaying() {
        return animationPlaying;
    }

    /// Updates the toggle icon, tooltip and accessible text for the current state.
    private void updateAnimationButton() {
        String label = i18n(animationPlaying
                ? "account.skin.animation.pause"
                : "account.skin.animation.play");
        animationButton.setGraphic((animationPlaying ? SVG.PAUSE : SVG.PLAY_ARROW)
                .createIcon(animationPlaying ? 14 : 15));
        animationButton.setAccessibleText(label);
        animationTooltip.setText(label);
    }

    /// Resets every limb rotation touched by the built-in animations to the rest pose.
    private void resetAnimationPose() {
        canvas.larm.getXRotate().setAngle(0);
        canvas.rarm.getXRotate().setAngle(0);
        canvas.lleg.getXRotate().setAngle(0);
        canvas.rleg.getXRotate().setAngle(0);
        canvas.larm.getZRotate().setAngle(0);
        canvas.rarm.getZRotate().setAngle(0);
    }

    /// Builds the cropped landscape backdrop for the preview card.
    ///
    /// @return the backdrop image view
    private ImageView createBackdrop() {
        Image backdrop = FXUtils.newBuiltinImage("/assets/img/wallpapers/2021-08-26.jpg");
        ImageView view = new ImageView(backdrop);
        view.setSmooth(true);
        view.setPreserveRatio(false);
        view.setFitWidth(PREVIEW_WIDTH);
        view.setFitHeight(PREVIEW_HEIGHT);
        view.setMouseTransparent(true);
        view.setEffect(new BoxBlur(3.5, 3.5, 2));

        double sourceWidth = backdrop.getWidth();
        double sourceHeight = backdrop.getHeight();
        double targetAspect = PREVIEW_WIDTH / PREVIEW_HEIGHT;
        double sourceAspect = sourceWidth / sourceHeight;
        double cropWidth;
        double cropHeight;
        if (sourceAspect > targetAspect) {
            cropHeight = sourceHeight;
            cropWidth = sourceHeight * targetAspect;
        } else {
            cropWidth = sourceWidth;
            cropHeight = sourceWidth / targetAspect;
        }
        view.setViewport(new Rectangle2D(
                (sourceWidth - cropWidth) / 2,
                (sourceHeight - cropHeight) / 2,
                cropWidth,
                cropHeight
        ));
        return view;
    }

    /// Creates the subtle gradient that keeps the controls legible over the image.
    ///
    /// @return the overlay region
    private Region createShade() {
        Region shade = new Region();
        shade.getStyleClass().add("skin-preview-shade");
        shade.setMouseTransparent(true);
        return shade;
    }

    /// Installs PNG drag-and-drop handling for replacing the skin texture.
    private void installDragAndDrop() {
        setOnDragOver(event -> {
            if (hasPngFile(event.getDragboard())) {
                event.acceptTransferModes(TransferMode.COPY);
                addDropHighlight();
            } else {
                removeDropHighlight();
            }
            event.consume();
        });
        setOnDragEntered(event -> {
            if (hasPngFile(event.getDragboard())) {
                addDropHighlight();
            }
        });
        setOnDragExited(event -> removeDropHighlight());
        setOnDragDropped(event -> {
            removeDropHighlight();
            Dragboard dragboard = event.getDragboard();
            if (dragboard.hasFiles() && !dragboard.getFiles().isEmpty()) {
                Path path = dragboard.getFiles().get(0).toPath();
                boolean accepted = SkinImageSupport.isPng(path);
                if (accepted) {
                    onSkinDropped.accept(path);
                }
                event.setDropCompleted(accepted);
            } else {
                event.setDropCompleted(false);
            }
            event.consume();
        });
    }

    /// Returns whether a dragboard carries at least one PNG file.
    ///
    /// @param dragboard the dragboard to inspect
    /// @return `true` if a PNG file is available
    private static boolean hasPngFile(@Nullable Dragboard dragboard) {
        return dragboard != null
                && dragboard.hasFiles()
                && !dragboard.getFiles().isEmpty()
                && SkinImageSupport.isPng(dragboard.getFiles().get(0).toPath());
    }

    /// Shows the drag target highlight on the preview.
    private void addDropHighlight() {
        if (!getStyleClass().contains("skin-preview-drop")) {
            getStyleClass().add("skin-preview-drop");
        }
    }

    /// Removes the drag target highlight from the preview.
    private void removeDropHighlight() {
        getStyleClass().remove("skin-preview-drop");
    }

    /// Updates the 3D model and its equipped cape.
    ///
    /// @param skin the skin state to display
    public void setSkin(Skin skin) {
        canvas.updateSkin(skin.skin(), skin.model().isSlim(), skin.cape());
    }

    /// Shows or hides the initial loading spinner.
    ///
    /// @param loading whether account textures are still loading
    public void setLoading(boolean loading) {
        spinner.setVisible(loading);
    }

    /// Returns the 3D canvas, primarily for testing view transformations.
    ///
    /// @return the embedded skin canvas
    SkinCanvas getCanvas() {
        return canvas;
    }
}
