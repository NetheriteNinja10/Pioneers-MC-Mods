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
        boolean typing = view.typing();
        if (typing && e.isPaste()) {
            minecraft.keyboardHandler.getClipboard().strip().chars().forEach(ch -> view.typed((char) ch));
            return true;
        }
        view.key(glfw(e.key()));
        return typing || super.keyPressed(e);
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
