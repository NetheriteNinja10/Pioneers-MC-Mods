package org.pioneers.utility.mc;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        // with no world behind, the last frame would stay and smear
        if (minecraft.level == null) extractPanorama(graphics, delta);
        if (!view.transparent()) extractTransparentBackground(graphics);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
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
        int code = glfw(e.key());
        // the editor's Ctrl shortcuts, numbered as the older versions number letters
        if (code == 0 && minecraft.hasControlDown()) code = letter(e.key());
        view.key(code);
        return typing || super.keyPressed(e);
    }

    private static int letter(int key) {
        if (key == InputConstants.KEY_A) return 'A';
        if (key == InputConstants.KEY_C) return 'C';
        if (key == InputConstants.KEY_V) return 'V';
        if (key == InputConstants.KEY_X) return 'X';
        if (key == InputConstants.KEY_Z) return 'Z';
        return 0;
    }

    /** 26.x numbers keys as SDL does; the shared views expect the older numbers. */
    private static int glfw(int key) {
        if (key == InputConstants.KEY_ESCAPE) return 256;
        if (key == InputConstants.KEY_RETURN) return 257;
        if (key == InputConstants.KEY_NUMPADENTER) return 335;
        if (key == InputConstants.KEY_BACKSPACE) return 259;
        if (key == InputConstants.KEY_RIGHT) return 262;
        if (key == InputConstants.KEY_LEFT) return 263;
        if (key == InputConstants.KEY_DOWN) return 264;
        if (key == InputConstants.KEY_UP) return 265;
        if (key == InputConstants.KEY_TAB) return 258;
        if (key == InputConstants.KEY_DELETE) return 261;
        if (key == InputConstants.KEY_PAGEUP) return 266;
        if (key == InputConstants.KEY_PAGEDOWN) return 267;
        if (key == InputConstants.KEY_HOME) return 268;
        if (key == InputConstants.KEY_END) return 269;
        return 0;
    }

    /** Typed characters only arrive while text input is switched on, which the game does for its own text boxes. */
    @Override
    protected void init() {
        minecraft.textInputManager().startTextInput(this);
    }

    @Override
    public void removed() {
        minecraft.textInputManager().stopTextInput(this);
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
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
