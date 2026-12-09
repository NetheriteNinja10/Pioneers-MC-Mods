package org.pioneers.utility.mc;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;
import org.pioneers.utility.core.BorderArt;
import org.pioneers.utility.core.Config;
import org.pioneers.utility.core.Game;
import org.pioneers.utility.core.ItemStyles;
import org.pioneers.utility.core.TooltipArt;

/** Item borders in slots and the hotbar, and the looks of item tooltips. */
public final class ItemLooks {
    /** the tooltip about to be drawn, from the moment the game asks for an item's text */
    private static Config.TooltipStyle style;
    private static Game.Stack stack;
    private static long asked;
    /** the one the game has queued to draw at the end of the frame; null when what is queued is not an item's */
    private static Config.TooltipStyle queuedStyle;
    private static Game.Stack queuedStack;

    private ItemLooks() {
    }

    private static double seconds() {
        return System.currentTimeMillis() % 3_600_000 / 1000.0;
    }

    public static void slot(GuiGraphicsExtractor graphics, ItemStack item, int x, int y, boolean hotbar) {
        Config.Borders cfg = Config.data.borders;
        if (!cfg.enabled || item.isEmpty() || !(hotbar ? cfg.hotbar : cfg.inventories)) return;
        Game.Stack s = McGame.stack(item);
        Config.BorderStyle border = ItemStyles.border(s);
        if (border != null) BorderArt.draw(new McCanvas(graphics), border, s.colour(), x, y, seconds());
    }

    /** the game has made an item's tooltip text: remember the item, and dress up the name */
    public static List<Component> lines(ItemStack item, List<Component> lines) {
        style = null;
        if (!Config.data.tooltips.enabled || item.isEmpty() || lines.isEmpty()) return lines;
        Game.Stack s = McGame.stack(item);
        Config.TooltipStyle found = ItemStyles.tooltip(s);
        if (found == null) return lines;
        style = found;
        stack = s;
        asked = System.nanoTime();
        List<Component> out = new ArrayList<>(lines);
        Component name = out.get(0);
        int[] colours = ItemStyles.nameColours(found, s.colour(), name.getString().length(), seconds());
        if (colours != null) out.set(0, painted(name, colours));
        if (!found.subtitle.isBlank()) {
            out.add(1, Component.literal(found.subtitle).withStyle(Style.EMPTY.withColor(0xB9A6D6).withItalic(true)));
        }
        return out;
    }

    /** the same text with a colour of its own for every letter */
    private static Component painted(Component text, int[] colours) {
        MutableComponent out = Component.empty();
        int[] at = {0};
        text.visitUnbounded((own, string) -> {
            for (int i = 0; i < string.length(); ) {
                if (string.charAt(i) == '§' && i + 1 < string.length()) { // a formatting code, not a letter
                    i += 2;
                    continue;
                }
                int end = i + Character.charCount(string.codePointAt(i));
                out.append(Component.literal(string.substring(i, end))
                        .setStyle(own.withColor(colours[Math.min(at[0], colours.length - 1)])));
                at[0] += end - i;
                i = end;
            }
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }

    /** the game has queued a tooltip, replacing any other; it is the item's if its text was just made */
    public static void queued() {
        boolean fresh = style != null && System.nanoTime() - asked < 100_000_000L;
        queuedStyle = fresh ? style : null;
        queuedStack = stack;
        style = null;
    }

    /** true when our background took the place of the game's */
    public static boolean background(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        Config.TooltipStyle draw = queuedStyle;
        Game.Stack item = queuedStack;
        queuedStyle = null;
        if (draw == null && style != null && System.nanoTime() - asked < 100_000_000L) { // drawn at once
            draw = style;
            item = stack;
            style = null;
        }
        if (draw == null) return false;
        TooltipArt.draw(new McCanvas(graphics), draw, item, x, y, width, height, seconds());
        return true;
    }
}
