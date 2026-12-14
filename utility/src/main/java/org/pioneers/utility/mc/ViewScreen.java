package org.pioneers.utility.mc;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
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
    public boolean mouseClicked(double x, double y, int button) {
        if (view.capturing()) {
            // the left and right buttons call it off; the middle and side ones can be bound
            boolean plain = button == InputConstants.MOUSE_BUTTON_LEFT || button == InputConstants.MOUSE_BUTTON_RIGHT;
            view.captured(plain ? null : InputConstants.Type.MOUSE.getOrCreate(button).getName());
            return true;
        }
        return view.click(x, y, button) || super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        view.drag(x, y, dx, dy);
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        view.release(x, y);
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        view.scroll(x, y, vertical);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (view.capturing()) {
            view.captured(key == InputConstants.KEY_ESCAPE ? null : InputConstants.getKey(key, scan).getName());
            return true;
        }
        boolean typing = view.typing();
        if (typing && Screen.isPaste(key)) {
            String clip = minecraft.keyboardHandler.getClipboard();
            if (!view.paste(clip)) clip.strip().chars().forEach(ch -> view.typed((char) ch));
            return true;
        }
        view.key(key);
        return typing || super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean charTyped(char ch, int modifiers) {
        view.typed(ch);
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
