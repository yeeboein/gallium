package dev.gallium.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.network.chat.Component;

/**
 * A line of coloured text, as a widget.
 * We use a widget instead of drawing text by hand because the method that draws a screen
 * changed its arguments between Minecraft 26.3 and 26.4. Widgets work on both.
 */
final class Label extends StringWidget {
    private final Font font;
    private final int centerX;     // where the middle of the text goes (or the left edge if !centered)
    private final int rgb;
    private final boolean centered;

    Label(Font font, int x, int y, String text, int rgb, boolean centered) {
        super(x, y, 10, 10, Component.empty(), font);
        this.font = font;
        this.centerX = x;
        this.rgb = rgb;
        this.centered = centered;
        set(text);
    }

    void set(String text) {
        Component c = Component.literal(text).withColor(rgb);
        setMessage(c);
        int w = Math.max(1, font.width(c));
        setWidth(w);
        setX(centered ? centerX - w / 2 : centerX);
    }
}
