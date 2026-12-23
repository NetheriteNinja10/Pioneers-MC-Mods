package org.pioneers.beta.client;

import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.pioneers.utility.core.UiView;

/** One of the shared screens as a beta screen. */
public class ViewScreen extends Screen {
    public final UiView view;
    private final Screen parent;
    private int held = -1;
    private double lastX;
    private double lastY;

    public ViewScreen(UiView view, Screen parent) {
        this.view = view;
        this.parent = parent;
    }

    public Screen parent() {
        return parent;
    }

    @Override
    public void init() {
        Keyboard.enableRepeatEvents(true);
    }

    @Override
    public void removed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void render(int mouseX, int mouseY, float delta) {
        if (minecraft.world == null) renderBackgroundTexture(0);
        else if (!view.transparent()) renderBackground();
        if (held >= 0) {
            if (mouseX != lastX || mouseY != lastY) view.drag(mouseX, mouseY, mouseX - lastX, mouseY - lastY);
            lastX = mouseX;
            lastY = mouseY;
        }
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        view.render(new BetaCanvas(), mouseX, mouseY);
    }

    @Override
    public void onMouseEvent() {
        int x = Mouse.getEventX() * width / minecraft.displayWidth;
        int y = height - Mouse.getEventY() * height / minecraft.displayHeight - 1;
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) view.scroll(x, y, Math.signum(wheel));
        int button = Mouse.getEventButton();
        if (button < 0) return;
        if (Mouse.getEventButtonState()) {
            if (view.capturing()) {
                view.captured(button < 2 ? null : Keybinds.mouse(button));
                return;
            }
            held = button;
            lastX = x;
            lastY = y;
            view.click(x, y, button);
        } else if (button == held) {
            held = -1;
            view.release(x, y);
        }
    }

    @Override
    protected void keyPressed(char character, int code) {
        if (view.capturing()) {
            view.captured(code == Keyboard.KEY_ESCAPE ? null : Keybinds.keyboard(code));
            return;
        }
        boolean control = Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL);
        if (control && code == Keyboard.KEY_V) {
            String text = getClipboard();
            if (text != null && !view.paste(text)) {
                for (char c : text.toCharArray()) if (c >= ' ') view.typed(c);
            }
            return;
        }
        if (code == Keyboard.KEY_ESCAPE) {
            if (view.typing()) view.key(256);
            else close();
            return;
        }
        int glfw = glfw(code);
        if (glfw != 0) view.key(glfw);
        if (!control && character >= ' ' && character != 127) view.typed(character);
    }

    public void close() {
        view.closed();
        minecraft.setScreen(parent);
    }

    /** the shared code speaks GLFW's key numbers */
    private static int glfw(int code) {
        return switch (code) {
            case Keyboard.KEY_ESCAPE -> 256;
            case Keyboard.KEY_RETURN, Keyboard.KEY_NUMPADENTER -> 257;
            case Keyboard.KEY_TAB -> 258;
            case Keyboard.KEY_BACK -> 259;
            case Keyboard.KEY_INSERT -> 260;
            case Keyboard.KEY_DELETE -> 261;
            case Keyboard.KEY_RIGHT -> 262;
            case Keyboard.KEY_LEFT -> 263;
            case Keyboard.KEY_DOWN -> 264;
            case Keyboard.KEY_UP -> 265;
            case Keyboard.KEY_PRIOR -> 266;
            case Keyboard.KEY_NEXT -> 267;
            case Keyboard.KEY_HOME -> 268;
            case Keyboard.KEY_END -> 269;
            default -> {
                String name = Keyboard.getKeyName(code);
                yield name != null && name.length() == 1 ? name.charAt(0) : 0;
            }
        };
    }
}
