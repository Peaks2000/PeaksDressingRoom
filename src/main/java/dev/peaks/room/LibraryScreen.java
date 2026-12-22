// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class LibraryScreen extends Screen {

    private final DressingScreen editor;
    private final Account.Link account;
    private Sync synced;
    private BedrockLibrary.Item selected;
    private BedrockLibrary.Category category = BedrockLibrary.Category.SKIN;
    private String search = "", failure = "";
    private boolean started, loading;
    private int side, gridX, gridY, columns, cell, rows, page, hoverX, hoverY;

    private record Sync(BedrockLibrary.Snapshot snapshot, List<Look> local, String starter) {}

    LibraryScreen(DressingScreen editor, Account.Link account) {
        super(Component.literal("Character Creator"));
        this.editor = editor;
        this.account = account;
    }

    @Override
    protected void init() {
        side = Math.clamp(width / 4, 78, 110);
        gridX = side + 10;
        gridY = 44;
        int gridWidth = width - gridX - 6;
        columns = Math.max(1, gridWidth / 58);
        cell = gridWidth / columns;
        rows = Math.max(1, (height - gridY - 46) / (cell + 10));
        button(6, 4, 44, "‹ Back", "Back to the editor.", this::onClose);
        button(width - 76, 4, 70, loading ? "Syncing…" : "Sync", "Read your Bedrock account again.", this::sync)
                .active = !loading;
        if (!started) {
            started = true;
            sync();
            return;
        }

        var categories = BedrockLibrary.Category.values();
        int rowHeight = categoryHeight();
        for (int i = 0; i < categories.length; i++) {
            var next = categories[i];
            long count = items().stream().filter(item -> item.category() == next).count();
            var tab = addRenderableWidget(Button.builder(Component.literal(fit(next.label + "  " + count, side - 8)), b -> {
                category = next;
                selected = null;
                page = 0;
                rebuildWidgets();
            }).bounds(6, 24 + i * rowHeight, side, rowHeight - 1).build());
            tab.active = category != next && count > 0;
        }

        var field = addRenderableWidget(new EditBox(font, gridX, 24, gridWidth, 16, Component.literal("Search")));
        field.setHint(Component.literal("Search " + category.label.toLowerCase(Locale.ROOT)));
        field.setValue(search);
        field.setResponder(value -> {
            if (value.equals(search)) return;
            search = value;
            page = 0;
            selected = null;
            // Preserve keyboard focus while refreshing the filtered results.
            int cursor = field.getCursorPosition();
            rebuildWidgets();
            children().stream().filter(EditBox.class::isInstance).findFirst().ifPresent(widget -> {
                setFocused(widget);
                ((EditBox) widget).moveCursorTo(cursor, false);
            });
        });

        int footer = height - 22;
        button(gridX, footer, 20, "‹", "Previous page", () -> changePage(-1)).active = page > 0;
        button(gridX + 22, footer, 20, "›", "Next page", () -> changePage(1)).active = page + 1 < pages();
        int toggle = 104;
        button(width - 6 - toggle, footer, toggle, "Cache: " + (Thumbnails.CACHE.enabled() ? "On" : "Off"),
                "Keep preview pictures on disk. Turning this off deletes the saved ones.", () -> {
                    Room.togglePreviewCache();
                    rebuildWidgets();
                });
        var match = selected == null ? currentLook() : matchedItem();
        boolean starter = selected == null && match == null && synced != null && synced.starter() != null;
        int action = width - 6 - toggle - 4 - (gridX + 46);
        button(gridX + 46, footer, action,
                match != null ? "Wear " + (selected == null ? "current look" : selected.title())
                        : starter ? "Use " + synced.starter() : "Import from Bedrock…",
                match != null ? "Opens it in the editor. Press Equip there."
                        : "Store items must be worn in real Bedrock first. Host a LAN world there and join it, and your look is saved.",
                () -> {
                    if (match != null) edit(match, "Bedrock cosmetic");
                    else if (starter) {
                        minecraft.gui.setScreen(editor);
                        editor.importBase(synced.starter());
                    } else editor.openImport();
                });
    }

    private int categoryHeight() {
        return Math.clamp((height - 26) / BedrockLibrary.Category.values().length, 12, 20);
    }

    private List<BedrockLibrary.Item> items() {
        return synced == null ? List.of() : synced.snapshot().items();
    }

    private List<BedrockLibrary.Item> results() {
        String query = search.strip().toLowerCase(Locale.ROOT);
        return items().stream().filter(item -> item.category() == category
                && item.title().toLowerCase(Locale.ROOT).contains(query)).toList();
    }

    private int pages() {
        return Math.max(1, Math.ceilDiv(results().size(), columns * rows));
    }

    private void changePage(int delta) {
        int next = Math.clamp(page + delta, 0, pages() - 1);
        if (next == page) return;
        page = next;
        selected = null;
        rebuildWidgets();
    }

    private BedrockLibrary.Item itemAt(double x, double y) {
        int column = (int) Math.floor((x - gridX) / cell), row = (int) Math.floor((y - gridY) / (cell + 10));
        if (column < 0 || column >= columns || row < 0 || row >= rows) return null;
        var results = results();
        int index = page * columns * rows + row * columns + column;
        return index < results.size() ? results.get(index) : null;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        var item = itemAt(event.x(), event.y());
        if (item != null && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            selected = item;
            rebuildWidgets();
            return true;
        }
        return super.mouseClicked(event, twice);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (dy == 0 || x < gridX) return super.mouseScrolled(x, y, dx, dy);
        changePage(dy > 0 ? -1 : 1);
        return true;
    }

    private Look currentLook() {
        if (synced == null || synced.snapshot().active() == null) return null;
        return synced.local().stream().filter(look -> Account.matches(synced.snapshot().active(), look)).findFirst().orElse(null);
    }

    private Look matchedItem() {
        return selected == null || synced == null ? null
                : synced.local().stream().filter(selected::matches).findFirst().orElse(null);
    }

    private void edit(Look look, String source) {
        if (!account.current()) {
            Room.open(editor.parentScreen());
            return;
        }
        minecraft.gui.setScreen(editor);
        editor.importLook(look.copy(), source);
    }

    private Button button(int x, int y, int width, String label, String help, Runnable action) {
        String shown = fit(label, width - 10);
        return addRenderableWidget(Button.builder(Component.literal(shown), ignored -> action.run())
                .bounds(x, y, width, 18).tooltip(Tooltip.create(Component.literal(help))).build());
    }

    private String fit(String label, int width) {
        return font.width(label) <= width ? label : font.plainSubstrByWidth(label, Math.max(0, width - 8)) + "…";
    }

    private void sync() {
        if (loading || !account.current()) return;
        loading = true;
        failure = "";
        Thumbnails.retry();
        var known = Room.imports(account.owner());
        var locale = minecraft.options.languageCode;
        rebuildWidgets();
        CompletableFuture.supplyAsync(() -> {
            try {
                var snapshot = BedrockLibrary.read(account, locale);
                var local = new ArrayList<>(known);
                for (int i = 0; i < Wardrobe.SLOTS; i++) {
                    try {
                        var saved = Account.wardrobe(account.owner()).read(i);
                        if (saved != null) local.add(saved);
                    } catch (java.io.IOException ignored) {
                        // One unreadable slot must not break account sync.
                    }
                }
                String starter = null;
                if (snapshot.active() != null) {
                    try {
                        starter = Account.cast(snapshot.active());
                    } catch (Exception ignored) {
                        // The optional default-cast mappings may not be installed.
                    }
                }
                return new Sync(snapshot, List.copyOf(local), starter);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new java.util.concurrent.CompletionException(exception);
            }
        }).whenComplete((result, error) -> minecraft.execute(() -> {
            loading = false;
            if (minecraft.gui.screen() != this || !account.current()) return;
            if (error == null) synced = result;
            else failure = "Bedrock sync failed. Try Sync Library again.";
            page = 0;
            selected = null;
            // Open on the first group that has something in it.
            if (items().stream().noneMatch(item -> item.category() == category))
                items().stream().map(BedrockLibrary.Item::category).min(Comparator.naturalOrder())
                        .ifPresent(first -> category = first);
            rebuildWidgets();
        }));
    }

    @Override
    public void tick() {
        if (!account.current()) Room.open(editor.parentScreen());
    }

    @Override
    public void onClose() {
        if (account.current()) minecraft.gui.setScreen(editor);
        else Room.open(editor.parentScreen());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        g.fill(gridX - 2, 22, width - 4, height - 25, 0xb0101b26);
        super.extractRenderState(g);
        g.outline(6, 24 + category.ordinal() * categoryHeight(), side, categoryHeight() - 1, 0xff78e1d2);
        g.centeredText(font, "Character Creator  ·  " + account.displayName(), width / 2, 9, 0xffffffff);
        var results = results();
        var hovered = itemAt(hoverX, hoverY);
        for (int i = 0; i < columns * rows && page * columns * rows + i < results.size(); i++) {
            var item = results.get(page * columns * rows + i);
            int x = gridX + i % columns * cell, y = gridY + i / columns * (cell + 10);
            g.fill(x, y, x + cell - 2, y + cell + 8, item == hovered ? 0xff2b4256 : 0xff1b2c3b);
            if (item.equals(selected)) g.outline(x, y, cell - 2, cell + 8, 0xff78e1d2);
            var picture = Thumbnails.get(item.preview());
            if (picture != null) {
                int size = cell - 6;
                int w = picture.width() >= picture.height() ? size : size * picture.width() / picture.height();
                int h = picture.height() >= picture.width() ? size : size * picture.height() / picture.width();
                g.blit(GuiPipeline.TEXTURED, picture.id(), x + (cell - 2 - w) / 2, y + 2 + (size - h) / 2, 0, 0, w, h,
                        picture.width(), picture.height(), picture.width(), picture.height());
            } else {
                g.centeredText(font, "…", x + cell / 2 - 1, y + cell / 2 - 4, 0xff8ba3b5);
            }
            g.text(font, fit(item.title(), cell - 4), x + 2, y + cell - 2, 0xffffffff, false);
        }
        if (hovered != null) g.setTooltipForNextFrame(Component.literal(hovered.title()), hoverX, hoverY);

        String message = loading ? "Reading your Bedrock account…" : !failure.isEmpty() ? failure
                : synced != null && !synced.snapshot().inventoryStatus().isEmpty() ? synced.snapshot().inventoryStatus()
                : selected != null && matchedItem() == null
                        ? "Wear it in Bedrock first, then join its LAN world."
                : results.isEmpty() ? "Nothing in this group."
                : "Page " + (page + 1) + " of " + pages();
        g.centeredText(font, fit(message, width - gridX - 8), gridX + (width - gridX) / 2, height - 34, 0xffc2e8c3);
    }

    @Override
    public void mouseMoved(double x, double y) {
        hoverX = (int) x;
        hoverY = (int) y;
        super.mouseMoved(x, y);
    }
}
