package org.pioneers.utility.mc;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.pioneers.utility.core.UiView;

/** Hosts a version-neutral view. */
public final class ViewScreen extends Screen {
    private final UiView view;
    private final Screen parent;

    public ViewScreen(UiView view, Screen parent) {
        super(Component.literal("Pioneers Utility"));
        this.view = view;
        this.parent = parent;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        // with no world behind, the last frame would stay and smear
        if (minecraft.level == null) renderPanorama(graphics, delta);
        if (!view.transparent()) renderTransparentBackground(graphics);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        view.render(new McCanvas(graphics), mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
        if (view.capturing()) {
            // the left and right buttons call it off; the middle and side ones can be bound
            boolean plain = e.button() == InputConstants.MOUSE_BUTTON_LEFT || e.button() == InputConstants.MOUSE_BUTTON_RIGHT;
            view.captured(plain ? null : InputConstants.Type.MOUSE.getOrCreate(e.button()).getName());
            return true;
        }
        return view.click(e.x(), e.y(), e.button()) || super.mouseClicked(e, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        view.drag(e.x(), e.y(), dx, dy);
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        view.release(e.x(), e.y());
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        view.scroll(x, y, vertical);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (view.capturing()) {
            view.captured(e.key() == InputConstants.KEY_ESCAPE ? null : InputConstants.getKey(e).getName());
            return true;
        }
        boolean typing = view.typing();
        if (typing && e.isPaste()) {
            String clip = minecraft.keyboardHandler.getClipboard();
            if (!view.paste(clip)) clip.strip().chars().forEach(ch -> view.typed((char) ch));
            return true;
        }
        view.key(e.key());
        return typing || super.keyPressed(e);
    }

    @Override
    public boolean charTyped(CharacterEvent e) {
        for (char ch : Character.toChars(e.codepoint())) view.typed(ch);
        return true;
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        view.dropped(files);
    }

    @Override
    public void onClose() {
        view.closed();
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
