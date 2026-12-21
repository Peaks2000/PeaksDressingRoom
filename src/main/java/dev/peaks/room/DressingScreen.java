// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

final class DressingScreen extends Screen {
    private enum Tool { ROTATE, BRUSH, REPLACE }

    private final Screen parent;
    private final Account.Link account;
    private final Wardrobe wardrobe;
    private static final String[] CAST = {
            "Steve", "Alex", "Ari", "Efe", "Kai", "Makena", "Noor", "Sunny", "Zuri"};
    private static final int[] PALETTE = {0xff252639, 0xff677189, 0xfff4f4f7, 0xff623d31, 0xffb67752, 0xffefbb8f,
            0xffffdfaf, 0xffdc4b49, 0xfff39137, 0xffffd24e, 0xff92cb4a, 0xff299665, 0xff38cdcf, 0xff4186df,
            0xff9955d2, 0xfff270a4};
    private int slot, cast = -1, ticks, active;
    private int left, span, top, panel, panelWidth, px, py, pw, ph, footer, paletteY, nameY;
    private int ink = PALETTE[12];
    private float yaw = -.30f, pitch = -.07f, zoom = 1;
    private String status = "", name = "", hex = "38CDCF", origin = "";
    private Look look;
    private Preview preview;
    private Paint paint = new Paint();
    private Tool tool = Tool.ROTATE;
    private EditBox colorField;
    private boolean dirty, replacement, wearing, stroke, broken, empty;

    DressingScreen(Screen parent, Account.Link account) {
        super(Room.TITLE);
        this.parent = parent;
        this.account = account;
        this.wardrobe = Account.wardrobe(account.owner());
        this.active = wardrobe.active();
        this.slot = Math.max(0, active);
    }

    Screen parentScreen() {
        return parent;
    }

    boolean accountCurrent() {
        return account.current();
    }

    private static Component label(String s) {
        return Component.literal(s);
    }
    private Button button(int x, int y, int w, String text, String hint, Runnable run) {
        return addRenderableWidget(
                Button.builder(label(fit(text, w - 10)), b -> run.run()).bounds(x, y, w, 18).tooltip(label(hint)).build());
    }
    private void confirm(String title, String message, Runnable action) {
        minecraft.gui.setScreen(new ConfirmScreen(ok -> {
            minecraft.gui.setScreen(this);
            if (ok)
                action.run();
        }, label(title), label(message)));
    }
    private void leave(Runnable action) {
        if (dirty)
            confirm("Discard edits?", "Your saved characters will stay unchanged.", () -> {
                dirty = false;
                action.run();
            });
        else
            action.run();
    }
    @Override
    public void onClose() {
        leave(() -> minecraft.gui.setScreen(parent));
    }

    private Look starter(int index) throws IOException {
        String n = CAST[index];
        boolean slim = index == 1 || index == 3 || index == 4 || index == 7;
        var path = Identifier.withDefaultNamespace(
                "textures/entity/player/" + (slim ? "slim/" : "wide/") + n.toLowerCase(Locale.ROOT) + ".png");
        try (var in = minecraft.getResourceManager().open(path)) {
            return Look.png(n, in, slim);
        }
    }
    private void load() {
        try {
            var saved = wardrobe.read(slot);
            broken = false;
            empty = saved == null;
            origin = empty ? "Minecraft base" : "Local wardrobe";
            setLook(empty ? starter(0) : saved, false,
                    empty ? "Choose a base, open Bedrock Library, or import a skin file." : "Saved outfit loaded.");
        } catch (Exception e) {
            broken = true;
            empty = false;
            origin = "Minecraft base";
            try {
                setLook(starter(0), false, "Unreadable slot. Choose another or replace it.");
            } catch (Exception missing) {
                status = "Unable to load player textures.";
            }
        }
    }
    private void setLook(Look next, boolean edited, String message) {
        var view = preview(next);
        look = next;
        name = look.name();
        preview = view;
        paint = new Paint();
        dirty = edited;
        replacement = edited;
        status = message;
        rebuildWidgets();
    }
    private void refresh() {
        preview = preview(look);
        rebuildWidgets();
    }

    private Preview preview(Look current) {
        var view = new Preview(current, pw, ph);
        view.project(yaw, pitch, zoom);
        lastWidth = pw;
        lastHeight = ph;
        return view;
    }

    @Override
    protected void init() {
        if (!accountCurrent()) return;
        span = Math.min(width - 16, 520);
        left = (width - span) / 2;
        top = Math.max(4, (height - 238) / 2);
        panelWidth = Math.clamp(span / 2, 140, 188);
        panel = left + span - panelWidth;
        px = left;
        py = top + 48;
        pw = panel - left - 8;
        footer = Math.min(top + 214, height - 22);
        ph = Math.max(28, footer - py - 42);
        paletteY = py + 48;
        nameY = py + 35;
        if (look == null) {
            load();
            return;
        }
        if (preview == null || pw != lastWidth || ph != lastHeight) preview = preview(look);

        int slotWidth = Math.min(58, (span - 8) / Wardrobe.SLOTS);
        for (int i = 0; i < Wardrobe.SLOTS; i++) {
            int index = i;
            String text = (active == i ? "★ " : "") + "Slot " + (i + 1);
            button(left + i * slotWidth, top + 26, slotWidth - 3, text,
                    active == i ? "Selected to wear on Bedrock." : "Open this local wardrobe slot.",
                    () -> leave(() -> { slot = index; load(); })).active = i != slot;
        }

        int half = panelWidth / 2;
        boolean paintMode = tool != Tool.ROTATE;
        button(panel, py, half - 2, "Appearance", "Choose and rotate an outfit.",
                () -> setTool(Tool.ROTATE)).active = paintMode;
        button(panel + half, py, panelWidth - half, "Paint", "Edit the outfit’s texture.",
                () -> setTool(Tool.BRUSH)).active = !paintMode;
        if (paintMode) paintControls(half);
        else appearanceControls(half);

        int camera = footer - 39;
        button(left, camera, 22, "↶", "Rotate left.", () -> turn(-.45f));
        button(left + 24, camera, 22, "↷", "Rotate right.", () -> turn(.45f));
        button(left + 48, camera, 22, "−", "Zoom out.", () -> zoom(-.2f));
        button(left + 72, camera, 22, "+", "Zoom in.", () -> zoom(.2f));
        if (pw >= 145) button(left + 98, camera, 44, "Copy", "Copy to the next empty slot.", this::copySlot);

        int quarter = span / 4;
        button(left, footer, quarter - 2, "Save only", "Keep edits in this slot without changing what you wear.", () -> save(false));
        button(left + quarter, footer, quarter - 2, "Save & wear", "Save and apply the look to your Bedrock player.",
                () -> save(true)).active = !wearing;
        button(left + 2 * quarter, footer, quarter - 2, "Use My Java Skin", "Restore your Java profile skin for Bedrock.",
                this::useJavaSkin).active = !wearing;
        button(left + 3 * quarter, footer, span - 3 * quarter, "Done", "Close the Dressing Room.", this::onClose);
    }

    private void appearanceControls(int half) {
        var titleBox = addRenderableWidget(new EditBox(font, panel + 1, nameY, panelWidth - 2, 16, label("Outfit name")));
        titleBox.setMaxLength(24);
        titleBox.setValue(name);
        titleBox.setResponder(text -> { name = text; dirty = true; });
        int row = nameY + 20;
        int libraryWidth = panelWidth * 3 / 5;
        button(panel, row, libraryWidth - 2, "Bedrock Library", "Sync your active outfit and owned Bedrock cosmetics.",
                () -> minecraft.gui.setScreen(new LibraryScreen(this, account)));
        button(panel + libraryWidth, row, panelWidth - libraryWidth, "Import file", "Choose a PNG, skin pack or appearance received over LAN.",
                this::openImport);
        button(panel, row + 20, half - 2, "Next base skin", "Start from another Minecraft base skin.", () -> leave(() -> {
            try {
                cast = (cast + 1) % CAST.length;
                origin = "Minecraft base";
                setLook(starter(cast), true, "Base skin loaded. Choose Paint to edit it.");
            } catch (Exception exception) {
                status = "Could not load this Minecraft base skin.";
            }
        }));
        button(panel + half, row + 20, panelWidth - half, look.cape() ? "Cape: On" : "Cape: Off",
                "Show or hide the cape supplied with this look.", () -> {
                    look = new Look(look.name(), look.skin(), look.slim(), !look.cape());
                    dirty = true;
                    refresh();
                }).active = look.skin().capeData() != null;
        button(panel, row + 40, panelWidth, preview.classic ? "Arms: " + (look.slim() ? "Slim" : "Wide")
                        : preview.mesh ? "Model: 4D mesh" : "Model: Creator",
                preview.classic ? "Toggle slim or wide Java-style arms." : "The outfit supplies its own arm geometry.",
                () -> {
                    look = new Look(look.name(), look.skin(), !look.slim(), look.cape());
                    dirty = true;
                    refresh();
                }).active = preview.classic;
    }

    private void paintControls(int half) {
        button(panel, py + 23, half - 2, "Brush", "Paint individual texture pixels.", () -> setTool(Tool.BRUSH))
                .active = tool != Tool.BRUSH;
        button(panel + half, py + 23, panelWidth - half, "Replace color",
                "Replace every matching color in the selected texture.", () -> setTool(Tool.REPLACE))
                .active = tool != Tool.REPLACE;
        colorField = addRenderableWidget(new EditBox(font, panel + 23, paletteY + 30, 65, 16, label("Hex brush color")));
        colorField.setMaxLength(6);
        colorField.setValue(hex);
        colorField.setResponder(text -> {
            hex = text;
            if (text.matches("[0-9A-Fa-f]{6}")) ink = 0xff000000 | Integer.parseInt(text, 16);
        });
        button(panel + 94, paletteY + 29, panelWidth - 94, "Undo paint", "Undo the last brush stroke or colour replacement.",
                () -> { paint.undo(); dirty = true; });
    }

    private void setTool(Tool next) {
        tool = next;
        colorField = null;
        stroke = false;
        rebuildWidgets();
    }

    private void copySlot() {
        try {
            for (int i = 1; i < Wardrobe.SLOTS; i++) {
                int target = (slot + i) % Wardrobe.SLOTS;
                if (!Files.exists(wardrobe.folder().resolve("look-" + (target + 1) + ".json"))) {
                    wardrobe.store(target, new Look(name.strip(), look.skin(), look.slim(), look.cape()));
                    slot = target;
                    load();
                    status = "Copy saved in slot " + (target + 1) + ".";
                    return;
                }
            }
            status = "All five slots are in use.";
        } catch (Exception exception) {
            status = "Could not save a copy.";
        }
    }

    private int lastWidth, lastHeight;

    private void useJavaSkin() {
        try {
            if (!accountCurrent()) {
                status = "Account changed. Reopen Dressing Room.";
                return;
            }
            wardrobe.select(-1);
            active = -1;
            applySkin(null);
        } catch (IOException e) {
            status = "Could not save the selection.";
        }
    }

    private void applySkin(Look selection) {
        wearing = true;
        status = "Applying skin…";
        rebuildWidgets();
        Room.wear(selection, result -> {
            wearing = false;
            status = result;
            if (minecraft.gui.screen() == this) rebuildWidgets();
        });
    }
    private void zoom(float by) {
        zoom = Math.clamp(zoom + by, .5f, 2.5f);
        preview.project(yaw, pitch, zoom);
    }
    private void turn(float by) {
        yaw += by;
        preview.project(yaw, pitch, zoom);
    }
    void openImport() {
        if (accountCurrent()) minecraft.gui.setScreen(new ImportScreen(this, account.owner()));
        else Room.open(parent);
    }

    void importLook(Look next) {
        importLook(next, "Imported appearance");
    }

    void importLook(Look next, String source) {
        if (!accountCurrent()) {
            Room.open(parent);
            return;
        }
        leave(() -> {
            try {
                origin = source;
                setLook(next, true, "Outfit loaded into slot " + (slot + 1) + ". Choose Save & wear to apply it.");
            } catch (RuntimeException exception) {
                status = "This character could not be displayed.";
            }
        });
    }

    void importBase(String base) {
        int index = Arrays.asList(CAST).indexOf(base);
        if (index < 0) return;
        try {
            importLook(starter(index), "Bedrock active outfit");
        } catch (IOException exception) {
            status = "Could not load the matching Minecraft base skin.";
        }
    }

    private void save(boolean wear) {
        if (name.isBlank()) {
            status = "Give your character a name.";
            return;
        }
        Runnable write = () -> {
            try {
                if (!accountCurrent())
                    throw new IOException();
                var updated = new Look(name.strip(), look.skin(), look.slim(), look.cape());
                wardrobe.store(slot, updated);
                if (wear) {
                    wardrobe.select(slot);
                    active = slot;
                }
                dirty = false;
                replacement = false;
                broken = false;
                empty = false;
                if (wear) {
                    // The editor remains mutable while a packet is queued.
                    applySkin(updated.copy());
                } else {
                    status = "Saved in slot " + (slot + 1) + ". Choose Save & wear to apply it.";
                    rebuildWidgets();
                }
            } catch (Exception e) {
                status = "Save failed. Check disk space or skin size.";
            }
        };
        if ((replacement || broken) && Files.exists(wardrobe.folder().resolve("look-" + (slot + 1) + ".json")))
            confirm("Replace local slot " + (slot + 1) + "?", "This only changes your Peaks wardrobe.", write);
        else
            write.run();
    }
    @Override
    public void onFilesDrop(List<Path> files) {
        if (!accountCurrent() || wearing) return;
        var picker = new ImportScreen(this, account.owner());
        minecraft.gui.setScreen(picker);
        picker.onFilesDrop(files);
    }
    @Override
    public void tick() {
        super.tick();
        // Freeze the visible frame in the paint tools so picks and edits address the same texels.
        if (!accountCurrent()) {
            Room.open(parent);
            return;
        }
        if (preview != null && tool == Tool.ROTATE && preview.animate(++ticks))
            preview.project(yaw, pitch, zoom);
    }

    private String fit(String text, int maxWidth) {
        return font.width(text) <= maxWidth ? text : font.plainSubstrByWidth(text, Math.max(0, maxWidth - 8)) + "…";
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        g.centeredText(font, "Dressing Room", width / 2, top + 1, 0xffffffff);
        var summary = "Editing Slot " + (slot + 1) + "  ·  " + (dirty ? "Unsaved edits" : empty ? "Empty" : "Saved")
                + "  ·  Selected to wear: " + (active < 0 ? "Java skin" : "Slot " + (active + 1));
        g.centeredText(font, fit(summary, span), width / 2, top + 13, 0xffa6c3d7);
        if (!accountCurrent() || preview == null) return;

        int selectedSlot = Math.min(58, (span - 8) / Wardrobe.SLOTS);
        underline(g, left + slot * selectedSlot, top + 44, selectedSlot - 3);
        int half = panelWidth / 2;
        underline(g, tool == Tool.ROTATE ? panel : panel + half, py + 18,
                tool == Tool.ROTATE ? half - 2 : panelWidth - half);
        if (tool != Tool.ROTATE) {
            underline(g, tool == Tool.BRUSH ? panel : panel + half, py + 41,
                    tool == Tool.BRUSH ? half - 2 : panelWidth - half);
        }

        g.fill(px, py, px + pw, py + ph, 0xff132331);
        preview.draw(g, px, py);
        g.fill(px, py, px + pw, py + 13, 0xd9152636);
        g.text(font, fit(name + "  ·  " + origin, pw - 10), px + 5, py + 3, 0xffe4eef6, false);
        g.fill(px, py + ph - 13, px + pw, py + ph, 0xd9152636);
        var surface = preview.surfaceAt(hoverX - px, hoverY - py);
        var pixel = preview.at(hoverX - px, hoverY - py);
        String hint;
        if (tool == Tool.ROTATE) {
            hint = "Drag to rotate the outfit";
            g.text(font, "Outfit name", panel + 1, nameY - 10, 0xffa6c3d7, false);
        } else {
            hint = surface == null ? "Point at the model to pick a part"
                    : surface.region() + "  ·  " + surface.source() + "  (" + pixel.x() + ", " + pixel.y() + ")";
            drawPalette(g);
            if (surface != null && hoverY >= py + 13 && hoverY < py + ph - 13) {
                g.outline(hoverX - 3, hoverY - 3, 7, 7, 0xfff0ef9c);
                String edit = tool == Tool.BRUSH ? "Paint this pixel" : "Replace its color in this texture";
                g.setTooltipForNextFrame(label(surface.region() + " · " + edit + " · Right-click to pick color"), hoverX, hoverY);
            }
        }
        g.text(font, fit(hint, pw - 10), px + 5, py + ph - 10, 0xffaee2e1, false);
        g.centeredText(font, fit(status, span), width / 2, footer - 14, 0xffc2e8c3);
    }

    private void underline(GuiGraphicsExtractor graphics, int x, int y, int width) {
        graphics.fill(x + 2, y - 2, x + width - 2, y, 0xff78e1d2);
    }

    private void drawPalette(GuiGraphicsExtractor g) {
        int cell = panelWidth / 8;
        for (int i = 0; i < PALETTE.length; ++i) {
            int x = panel + i % 8 * cell, y = paletteY + i / 8 * 13;
            if (ink == PALETTE[i]) g.outline(x - 1, y - 1, cell, 13, 0xffffffff);
            g.fill(x, y, x + cell - 2, y + 11, PALETTE[i]);
        }
        g.fill(panel, paletteY + 30, panel + 18, paletteY + 46, ink);
    }

    private int hoverX, hoverY;

    @Override
    public void mouseMoved(double x, double y) {
        hoverX = (int) x;
        hoverY = (int) y;
        super.mouseMoved(x, y);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        if (!accountCurrent()) return false;
        int x = (int) e.x(), y = (int) e.y();
        int cell = panelWidth / 8;
        if (tool != Tool.ROTATE && x >= panel && x < panel + 8 * cell && y >= paletteY && y < paletteY + 26) {
            pick(PALETTE[(x - panel) / cell + 8 * ((y - paletteY) / 13)]);
            return true;
        }
        stroke = preview != null && x >= px && x < px + pw && y >= py + 13 && y < py + ph - 13;
        if (!stroke)
            return super.mouseClicked(e, twice);
        var p = preview.at(x - px, y - py);
        if (e.button() == 1) {
            if (tool != Tool.ROTATE && p != null) pick(p.color());
            stroke = false;
            return true;
        }
        if (e.button() != 0) {
            stroke = false;
            return false;
        }
        if (tool == Tool.BRUSH || tool == Tool.REPLACE) paint.begin();
        if (tool != Tool.ROTATE && p != null) {
            if (tool == Tool.BRUSH)
                paint.mark(p, ink);
            else
                paint.swap(p, ink);
            dirty = true;
        }
        return true;
    }
    private void pick(int c) {
        ink = c;
        hex = String.format("%06X", c & 0xffffff);
        if (colorField != null) colorField.setValue(hex);
    }
    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (!accountCurrent() || !stroke || e.button() != 0)
            return super.mouseDragged(e, dx, dy);
        if (tool == Tool.ROTATE) {
            pitch = Math.clamp(pitch + (float) dy * .025f, -1.55f, 1.55f);
            turn((float) dx * .025f);
        }
        if (tool == Tool.BRUSH) {
            int row = (int) e.y() - py;
            var p = row >= 13 && row < ph - 13 ? preview.at((int) e.x() - px, row) : null;
            if (p != null) {
                paint.mark(p, ink);
                dirty = true;
            }
        }
        return true;
    }
    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        stroke = false;
        return super.mouseReleased(e);
    }
}
