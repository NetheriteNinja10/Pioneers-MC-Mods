package org.pioneers.utility.core;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef;
import com.sun.jna.platform.win32.WinUser;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.StdCallLibrary;
import com.sun.jna.win32.W32APIOptions;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Windows raw mouse input read on its own thread, so high polling rates do not flood the render thread. While the
 * mouse is grabbed the legacy messages are switched off.
 *
 * <p>Adapted from RawInputBuffer by Walksy (https://github.com/Walksy/RawInputBuffer). Changes: registration only
 * lasts while grabbed, so GLFW's own callbacks stay in place. Its licence:
 *
 * <pre>
 * MIT License
 *
 * Copyright (c) 2026 Walksy
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 * </pre>
 */
public final class RawInput {
    /** button -1 is the wheel */
    public record Button(int button, boolean down, double wheel) {
    }

    public static final boolean SUPPORTED = System.getProperty("os.name", "").toLowerCase().startsWith("windows");
    private static final int WM_INPUT = 0x00FF, RID_INPUT = 0x10000003;
    private static final int RIDEV_REMOVE = 0x01, RIDEV_NOLEGACY = 0x30;
    private static final int HEADER = 8 + 2 * Native.POINTER_SIZE;

    private interface Api extends StdCallLibrary {
        Api INSTANCE = Native.load("user32", Api.class, W32APIOptions.DEFAULT_OPTIONS);

        boolean RegisterRawInputDevices(Device[] devices, int count, int size);

        int GetRawInputData(Pointer input, int command, Pointer data, IntByReference size, int headerSize);
    }

    @Structure.FieldOrder({"usagePage", "usage", "flags", "target"})
    public static class Device extends Structure {
        public short usagePage;
        public short usage;
        public int flags;
        public WinDef.HWND target;
    }

    private static final AtomicInteger DX = new AtomicInteger(), DY = new AtomicInteger();
    private static final ConcurrentLinkedQueue<Button> BUTTONS = new ConcurrentLinkedQueue<>();
    private static volatile WinDef.HWND window;
    private static volatile boolean active;
    private static Thread thread;

    private RawInput() {
    }

    public static boolean active() {
        return active;
    }

    /** the mouse was grabbed: take over mouse input */
    public static synchronized void grab() {
        if (!SUPPORTED) return;
        try {
            if (thread == null) start();
            if (window == null) return;
            DX.set(0);
            DY.set(0);
            BUTTONS.clear();
            active = register(RIDEV_NOLEGACY, window);
        } catch (Throwable e) {
            System.err.println("pioneers_utility: raw input unavailable: " + e);
        }
    }

    public static synchronized void release() {
        if (!active) return;
        active = false;
        register(RIDEV_REMOVE, null);
        BUTTONS.clear();
    }

    public static int[] takeMotion() {
        return new int[] {DX.getAndSet(0), DY.getAndSet(0)};
    }

    public static Button nextButton() {
        return BUTTONS.poll();
    }

    private static boolean register(int flags, WinDef.HWND target) {
        Device[] devices = (Device[]) new Device().toArray(1);
        devices[0].usagePage = 1;
        devices[0].usage = 2;
        devices[0].flags = flags;
        devices[0].target = target;
        devices[0].write();
        return Api.INSTANCE.RegisterRawInputDevices(devices, 1, devices[0].size());
    }

    private static void start() throws InterruptedException {
        Object ready = new Object();
        thread = new Thread(() -> loop(ready), "pioneers-raw-input");
        thread.setDaemon(true);
        synchronized (ready) {
            thread.start();
            ready.wait(2000);
        }
    }

    private static void loop(Object ready) {
        User32 user = User32.INSTANCE;
        String name = "PioneersRawInput" + System.nanoTime();
        WinDef.HINSTANCE instance = Kernel32.INSTANCE.GetModuleHandle(null);
        WinUser.WNDCLASSEX type = new WinUser.WNDCLASSEX();
        WinUser.WindowProc proc = (hwnd, msg, w, l) -> user.DefWindowProc(hwnd, msg, w, l);
        type.lpfnWndProc = proc;
        type.lpszClassName = name;
        type.hInstance = instance;
        user.RegisterClassEx(type);
        window = user.CreateWindowEx(0, name, name, 0, 0, 0, 0, 0, null, null, instance, null);
        synchronized (ready) {
            ready.notifyAll();
        }
        Memory buffer = new Memory(256);
        IntByReference size = new IntByReference();
        WinUser.MSG msg = new WinUser.MSG();
        while (user.GetMessage(msg, null, 0, 0) > 0) {
            if (msg.message == WM_INPUT && active) {
                size.setValue(256);
                Pointer handle = new Pointer(msg.lParam.longValue());
                if (Api.INSTANCE.GetRawInputData(handle, RID_INPUT, buffer, size, HEADER) > 0 && buffer.getInt(0) == 0) {
                    read(buffer);
                }
            }
            user.DispatchMessage(msg);
        }
        // keeps the callback reachable for as long as the window lives
        java.lang.ref.Reference.reachabilityFence(proc);
    }

    private static void read(Memory data) {
        if ((data.getShort(HEADER) & 1) == 0) {
            DX.addAndGet(data.getInt(HEADER + 12));
            DY.addAndGet(data.getInt(HEADER + 16));
        }
        int flags = data.getShort(HEADER + 4) & 0xFFFF;
        if (flags == 0) return;
        for (int i = 0; i < 5; i++) {
            if ((flags & 1 << 2 * i) != 0) BUTTONS.add(new Button(i, true, 0));
            if ((flags & 2 << 2 * i) != 0) BUTTONS.add(new Button(i, false, 0));
        }
        if ((flags & 0x0400) != 0) BUTTONS.add(new Button(-1, false, data.getShort(HEADER + 6) / 120.0));
    }
}
