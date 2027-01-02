/*
 * Copyright (c) 2026 Miquel Sas
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package msfx.app.trx.trading;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.scene.Scene;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import msfx.app.trx.trading.image.ImageObject;
import msfx.app.trx.trading.image.ImagePainter;
import msfx.app.trx.trading.image.ImagePosition;
import msfx.app.trx.trading.image.ImageScale;
import msfx.app.trx.trading.image.Level;
import msfx.app.trx.trading.image.Sheet;

/**
 * An image of the trading agent on the screen, shared by the player and by the
 * view where a person trades. It is drawn at the size of its space in pixels of
 * the screen, like a chart, and drawn again when the size changes; never
 * enlarged, so its lines are one pixel wide. The sheets are put together in one
 * color. At its right, out of it, the change of each line of the grid from the
 * last close (see {@link LevelStrip}), which the agent does not see.
 * <p>
 * Over the image there is a layer for what is only for the person, placed with
 * the heights of the prices.
 *
 * @author Miquel Sas
 */
class ImagePane extends HBox {

	/**
	 * The color of the strokes, a light gray.
	 */
	private static final int STROKE = 0xFFC8C8C8;
	/**
	 * The color of the pixels without a stroke.
	 */
	private static final int EMPTY = 0xFF18181C;
	/**
	 * The style of the space of the image, of its color, seen until it is drawn.
	 */
	private static final String AREA_STYLE = "-fx-background-color: rgb(24, 24, 28);";
	/**
	 * The least width and height of an image, in pixels: with less, nothing is
	 * drawn.
	 */
	private static final int MINIMUM = 20;

	/**
	 * The space of the image.
	 */
	private final StackPane area = new StackPane();
	/**
	 * The image.
	 */
	private final ImageView imageView = new ImageView();
	/**
	 * The layer over the image.
	 */
	private final Pane overlay = new Pane();
	/**
	 * The numbers of the grid, at the right of the image.
	 */
	private final LevelStrip strip;

	/**
	 * The painter of the images, null until there is one.
	 */
	private ImagePainter painter;
	/**
	 * The bar shown.
	 */
	private int index;
	/**
	 * The position shown, or null.
	 */
	private ImagePosition position;
	/**
	 * Tells the objects that are shown.
	 */
	private Predicate<ImageObject> shown;
	/**
	 * What to do after each drawing.
	 */
	private Runnable onDrawn = () -> { };
	/**
	 * The pixels of the image, of the size of its space, null until it is drawn.
	 */
	private WritableImage image;
	/**
	 * The scales of the image drawn, null until it is drawn.
	 */
	private ImageScale scale;
	/**
	 * The pixels of the screen in a unit of JavaFX, when the image was drawn.
	 */
	private double screen;
	/**
	 * Whether the image is waiting to be drawn again.
	 */
	private boolean marked;

	/**
	 * @param locale The locale of the numbers.
	 */
	ImagePane(Locale locale) {
		strip = new LevelStrip(locale);
		area.setStyle(AREA_STYLE);
		area.setMinSize(0, 0);
		imageView.setSmooth(false);
		// Out of the layout: its size follows the area, never the other way round.
		imageView.setManaged(false);
		overlay.setMinSize(0, 0);
		area.getChildren().addAll(imageView, overlay);
		ChangeListener<Number> resized = (observable, oldSize, newSize) -> redraw();
		area.widthProperty().addListener(resized);
		area.heightProperty().addListener(resized);
		HBox.setHgrow(area, Priority.ALWAYS);
		getChildren().addAll(area, strip);
		setMinSize(0, 0);
	}

	/**
	 * @param painter The painter of the images.
	 */
	void setPainter(ImagePainter painter) {
		this.painter = painter;
	}

	/**
	 * @param onDrawn What to do after each drawing, to place what is over the image.
	 */
	void setOnDrawn(Runnable onDrawn) {
		this.onDrawn = onDrawn;
	}

	/**
	 * @return The layer over the image, of its size.
	 */
	Pane getOverlay() {
		return overlay;
	}

	/**
	 * Shows the image of a bar.
	 *
	 * @param index    The bar.
	 * @param position The position, or null when out.
	 * @param shown    Tells the objects that are shown. The others still count for
	 *                 the limits of the image.
	 */
	void show(int index, ImagePosition position, Predicate<ImageObject> shown) {
		this.index = index;
		this.position = position;
		this.shown = shown;
		redraw();
	}

	/**
	 * @return Whether an image has been drawn, so the prices have a height.
	 */
	boolean isDrawn() {
		return scale != null;
	}

	/**
	 * @param price A price.
	 * @return Its height over the image drawn, from the top.
	 */
	double getHeightOf(double price) {
		double height = scale.heightOf(price) / screen;
		return height;
	}

	/**
	 * @param height A height over the image drawn, from the top; out of it, it is
	 *               taken to its edge.
	 * @return Its price.
	 */
	double getPriceAt(double height) {
		double inside = Math.clamp(height, 0, area.getHeight());
		double price = scale.priceAt(inside * screen);
		return price;
	}

	/**
	 * Marks the image to be drawn, once, after what is happening now: the width and
	 * the height change one after another.
	 */
	private void redraw() {
		if (marked || painter == null || shown == null) {
			return;
		}
		marked = true;
		Runnable draw = () -> drawImage();
		Platform.runLater(draw);
	}

	/**
	 * Draws the image at the size of its space, in pixels of the screen, the sheets
	 * shown put together: a pixel with a stroke in any of them. And the numbers of
	 * their levels.
	 */
	private void drawImage() {
		marked = false;
		Scene scene = area.getScene();
		if (scene == null || scene.getWindow() == null) {
			return;
		}
		screen = scene.getWindow().getOutputScaleX();
		int width = (int) Math.floor(area.getWidth() * screen);
		int height = (int) Math.floor(area.getHeight() * screen);
		if (width < MINIMUM || height < MINIMUM) {
			return;
		}
		int[] pixels = new int[width * height];
		Arrays.fill(pixels, EMPTY);
		List<Sheet> sheets = painter.draw(index, position, width, height);
		scale = painter.createScale(index, position, width, height);
		List<ImageObject> objects = painter.getObjects();
		List<Level> levels = new ArrayList<>();
		for (int i = 0; i < sheets.size(); i++) {
			ImageObject object = objects.get(i);
			if (shown.test(object)) {
				Sheet sheet = sheets.get(i);
				sheet.paint(pixels, STROKE);
				levels.addAll(object.getLevels(scale));
			}
		}
		if (image == null || image.getWidth() != width || image.getHeight() != height) {
			image = new WritableImage(width, height);
			imageView.setImage(image);
		}
		// A pixel of the image for each one of the screen.
		imageView.setFitWidth(width / screen);
		imageView.setFitHeight(height / screen);
		image.getPixelWriter().setPixels(0, 0, width, height, PixelFormat.getIntArgbInstance(), pixels, 0, width);
		strip.draw(levels, screen);
		onDrawn.run();
	}
}
